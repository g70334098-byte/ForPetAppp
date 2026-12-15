@file:Suppress("DEPRECATION", "SimpleDateFormat", "UseKtx")

package com.example.forpetapp.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.forpetapp.PersistentStorageManager
import com.example.forpetapp.data.PetHealthExtrasStore
import com.example.forpetapp.data.firebase.AdminOpsSyncManager
import com.example.forpetapp.data.model.BookingItem
import com.example.forpetapp.data.model.HospitalInfo
import com.example.forpetapp.data.model.WeightRecord
import com.example.forpetapp.domain.BookingPricingEngine
import com.example.forpetapp.domain.HospitalDistanceEngine
import com.example.forpetapp.util.ReportShareHelper
import java.util.Locale

/**
 * 🧭 보호자 앱 스마트 업그레이드 공용 컴포넌트 모음
 * - #4 배차 수락 전 예약 정보(시간·병원·픽업주소·메모) 실시간 수정 다이얼로그
 * - #4/#5/#8 예약 탭 상단 빠른 액션 허브 (예약 수정 · 펫보험 서류 원클릭 묶음 공유/저장 · 안심톡 안읽음 바로가기)
 * - #6 내 주변 114개 제휴 동물병원 GPS 거리순 정렬 & 원터치 필터 다이얼로그
 * - #7 반려동물 체중 변화 꺾은선 그래프(Canvas) & 완료 진료 타임라인 다이얼로그
 */

@Composable
fun BookingQuickActionsBar(
    bookingList: List<BookingItem>,
    unreadChatCountByOrder: Map<String, Int>,
    onEditBooking: (BookingItem) -> Unit,
    onOpenChat: (BookingItem) -> Unit,
    onOpenNearbyHospitals: () -> Unit,
) {
    val context = LocalContext.current
    val editableBooking = remember(bookingList.toList()) {
        bookingList.firstOrNull {
            BookingPricingEngine.isFreeCancellationAllowed(
                status = it.status,
                isCompleted = it.isCompleted,
                dispatchStatus = it.dispatchStatus
            )
        }
    }
    val insuranceTargetBooking = remember(bookingList.toList()) {
        bookingList.firstOrNull {
            it.isCompleted ||
                !it.receiptImageUri.isNullOrBlank() ||
                !it.clinicalNoteImageUri.isNullOrBlank() ||
                !it.prescriptionImageUri.isNullOrBlank() ||
                it.doctorNote.isNotBlank()
        } ?: bookingList.firstOrNull()
    }
    val chatTargetBooking = remember(bookingList.toList(), unreadChatCountByOrder) {
        bookingList.firstOrNull { (unreadChatCountByOrder[it.id] ?: 0) > 0 }
            ?: bookingList.firstOrNull { !it.isCompleted }
            ?: bookingList.firstOrNull()
    }
    val totalUnread = unreadChatCountByOrder.values.sum()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFFFFBEB),
        border = BorderStroke(1.dp, Color(0xFFFDE68A)),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "⚡ 스마트 케어 빠른 실행",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF92400E)
                )
                if (totalUnread > 0) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFFDC2626)
                    ) {
                        Text(
                            "💬 새 메시지 ${totalUnread}건",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (editableBooking != null) {
                    QuickActionChipButton(
                        emoji = "✏️",
                        label = "배차 전 예약 수정",
                        containerColor = Color(0xFFE0F2FE),
                        contentColor = Color(0xFF0369A1),
                        borderColor = Color(0xFF7DD3FC)
                    ) { onEditBooking(editableBooking) }
                }

                if (insuranceTargetBooking != null) {
                    QuickActionChipButton(
                        emoji = "🧾",
                        label = "펫보험 서류 묶음 공유",
                        containerColor = Color(0xFFECFDF5),
                        contentColor = Color(0xFF047857),
                        borderColor = Color(0xFF6EE7B7)
                    ) { ReportShareHelper.sharePetInsuranceBundle(context, insuranceTargetBooking) }
                    QuickActionChipButton(
                        emoji = "💾",
                        label = "보험서류 일괄저장",
                        containerColor = Color(0xFFF0FDF4),
                        contentColor = Color(0xFF15803D),
                        borderColor = Color(0xFF86EFAC)
                    ) { ReportShareHelper.saveAllInsuranceDocsToDevice(context, insuranceTargetBooking) }
                }

                if (chatTargetBooking != null) {
                    QuickActionChipButton(
                        emoji = "💬",
                        label = if (totalUnread > 0) "안심톡 ($totalUnread)" else "1:1 안심톡",
                        containerColor = if (totalUnread > 0) Color(0xFFFEE2E2) else Color(0xFFEEF2FF),
                        contentColor = if (totalUnread > 0) Color(0xFFB91C1C) else Color(0xFF3730A3),
                        borderColor = if (totalUnread > 0) Color(0xFFFCA5A5) else Color(0xFFC7D2FE)
                    ) { onOpenChat(chatTargetBooking) }
                }

                QuickActionChipButton(
                    emoji = "📍",
                    label = "내 주변 병원 거리순",
                    containerColor = Color(0xFFFFF7ED),
                    contentColor = Color(0xFFC2410C),
                    borderColor = Color(0xFFFDBA74),
                    onClick = onOpenNearbyHospitals
                )
            }
        }
    }
}

@Composable
private fun QuickActionChipButton(
    emoji: String,
    label: String,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(emoji, fontSize = 13.sp)
            Text(
                label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

/**
 * ✏️ #4 배차 수락 전 예약 정보 실시간 수정 다이얼로그
 */
@Composable
fun PreDispatchBookingEditDialog(
    booking: BookingItem,
    onDismiss: () -> Unit,
    onUpdated: (BookingItem) -> Unit,
) {
    val context = LocalContext.current
    var editedTime by remember(booking.id) { mutableStateOf(booking.time) }
    var editedHospital by remember(booking.id) { mutableStateOf(booking.hospitalName) }
    var editedPickupAddress by remember(booking.id) { mutableStateOf(booking.pickupAddress) }
    var editedSymptomNote by remember(booking.id) { mutableStateOf(booking.symptomNote) }
    var isSaving by remember { mutableStateOf(false) }

    val allHospitals = remember { PersistentStorageManager.loadHospitalList(context) }
    val matchingHospitals = remember(editedHospital) {
        val q = editedHospital.trim()
        if (q.length < 2) emptyList()
        else allHospitals
            .asSequence()
            .filter { it.name.contains(q, ignoreCase = true) || it.region.contains(q, ignoreCase = true) }
            .take(4)
            .toList()
    }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "✏️ 배차 전 예약 정보 수정",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp,
                    color = Color(0xFF0F172A)
                )
                Text(
                    "${booking.petName} • 주문번호 ${booking.id}",
                    fontSize = 11.5.sp,
                    color = Color(0xFF64748B)
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFEFF6FF),
                    border = BorderStroke(1.dp, Color(0xFFBFDBFE))
                ) {
                    Text(
                        "💡 가드가 배차를 수락하기 전에는 시간·방문 병원·픽업 주소·전달 메모를 수수료 없이 즉시 수정할 수 있습니다.",
                        fontSize = 11.5.sp,
                        color = Color(0xFF1E40AF),
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                OutlinedTextField(
                    value = editedTime,
                    onValueChange = { editedTime = it },
                    label = { Text("예약 희망 일시", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                OutlinedTextField(
                    value = editedHospital,
                    onValueChange = { editedHospital = it },
                    label = { Text("방문 동물병원", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                if (matchingHospitals.isNotEmpty() && matchingHospitals.none { it.name == editedHospital }) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("🏥 제휴 병원 빠른 선택", fontSize = 11.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                        matchingHospitals.forEach { h ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { editedHospital = h.name },
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFF8FAFC),
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(h.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(h.region, fontSize = 10.5.sp, color = Color(0xFF64748B))
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = editedPickupAddress,
                    onValueChange = { editedPickupAddress = it },
                    label = { Text("픽업 주소 (동/호수 포함)", fontSize = 12.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    maxLines = 2
                )

                OutlinedTextField(
                    value = editedSymptomNote,
                    onValueChange = { editedSymptomNote = it },
                    label = { Text("증상 및 가드 전달 메모", fontSize = 12.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    minLines = 2,
                    maxLines = 4
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving && editedTime.isNotBlank() && editedHospital.isNotBlank(),
                onClick = {
                    isSaving = true
                    AdminOpsSyncManager.updateOrderBeforeDispatch(
                        context = context,
                        booking = booking,
                        newTime = editedTime,
                        newHospitalName = editedHospital,
                        newPickupAddress = editedPickupAddress,
                        newSymptomNote = editedSymptomNote
                    ) { ok, msg ->
                        isSaving = false
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        if (ok) {
                            onUpdated(
                                booking.copy(
                                    time = editedTime.trim(),
                                    hospitalName = editedHospital.trim(),
                                    pickupAddress = editedPickupAddress.trim(),
                                    symptomNote = editedSymptomNote.trim()
                                )
                            )
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(if (isSaving) "저장 중..." else "수정 완료", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) {
                Text("닫기", color = Color(0xFF64748B))
            }
        }
    )
}

/**
 * 📍 #6 내 주변 114개 제휴 동물병원 GPS 거리순 정렬 & 원터치 필터 다이얼로그
 */
@Composable
fun NearbyHospitalsDistanceDialog(
    onDismiss: () -> Unit,
    onSelectForBooking: (HospitalInfo) -> Unit,
) {
    val context = LocalContext.current
    val allHospitals = remember { PersistentStorageManager.loadHospitalList(context) }

    val userCoords = remember { resolveBestUserLatLng(context) }
    val userLat = userCoords.first
    val userLng = userCoords.second
    val isRealGps = userCoords.third

    var selectedFilter by remember { mutableStateOf(HospitalDistanceEngine.HospitalFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }

    val sortedHospitals = remember(allHospitals, selectedFilter, searchQuery, userLat, userLng) {
        HospitalDistanceEngine.filterAndSortByDistance(
            hospitals = allHospitals,
            userLat = userLat,
            userLng = userLng,
            filter = selectedFilter,
            searchQuery = searchQuery,
            coordProvider = { h -> PersistentStorageManager.getHospitalLatLng(h.name, h.address) }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFFFAF7F2),
            shadowElevation = 12.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 상단 헤더
                Surface(
                    color = Color(0xFF0F172A),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "📍 내 주변 제휴 동물병원 (${sortedHospitals.size}곳)",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp
                            )
                            Text(
                                if (isRealGps) "🟢 내 스마트폰 GPS 기준 가까운 순 정렬"
                                else "📍 부산 중심 기준 정렬 (GPS 권한 허용 시 내 위치 자동 반영)",
                                color = if (isRealGps) Color(0xFF86EFAC) else Color(0xFFFDE68A),
                                fontSize = 11.sp
                            )
                        }
                        TextButton(onClick = onDismiss) {
                            Text("닫기 ✕", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // 검색 + 필터 칩
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("병원명, 구/군(해운대, 양산, 명지), 진료과 검색", fontSize = 12.5.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White
                        )
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HospitalDistanceEngine.HospitalFilter.entries.forEach { filter ->
                            val isSelected = selectedFilter == filter
                            Surface(
                                modifier = Modifier.clickable { selectedFilter = filter },
                                shape = RoundedCornerShape(20.dp),
                                color = if (isSelected) Color(0xFF0284C7) else Color.White,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) Color(0xFF0284C7) else Color(0xFFCBD5E1)
                                )
                            ) {
                                Text(
                                    filter.label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color.White else Color(0xFF334155),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                // 병원 목록
                if (sortedHospitals.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("조건에 맞는 제휴 병원이 없습니다.", color = Color(0xFF64748B), fontSize = 13.5.sp)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(sortedHospitals, key = { "${it.hospital.name}_${it.hospital.address}" }) { item ->
                            val h = item.hospital
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                shadowElevation = 1.dp,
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
                                            h.name,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 15.sp,
                                            color = Color(0xFF0F172A),
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color(0xFFE0F2FE)
                                        ) {
                                            Text(
                                                item.distanceEtaLabel,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFF0369A1),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }

                                    Text(
                                        "📍 [${h.region}] ${h.address}",
                                        fontSize = 12.sp,
                                        color = Color(0xFF475569),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    if (h.businessHours.isNotBlank() || h.parkingInfo.isNotBlank()) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.horizontalScroll(rememberScrollState())
                                        ) {
                                            if (h.businessHours.isNotBlank()) {
                                                Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFF1F5F9)) {
                                                    Text(
                                                        "🕒 ${h.businessHours}",
                                                        fontSize = 10.5.sp,
                                                        color = Color(0xFF334155),
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                            if (h.parkingInfo.isNotBlank()) {
                                                Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFECFDF5)) {
                                                    Text(
                                                        "🅿️ ${h.parkingInfo}",
                                                        fontSize = 10.5.sp,
                                                        color = Color(0xFF047857),
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                val digits = h.phone.filter { it.isDigit() }
                                                if (digits.isNotBlank()) {
                                                    try {
                                                        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$digits")))
                                                    } catch (_: Exception) {
                                                        Toast.makeText(context, "전화번호: ${h.phone}", Toast.LENGTH_SHORT).show()
                                                    }
                                                } else {
                                                    Toast.makeText(context, "등록된 병원 연락처가 없습니다.", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(vertical = 8.dp)
                                        ) {
                                            Text("📞 전화", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                ReportShareHelper.launchHospitalNavigation(context, h.name, h.address)
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(vertical = 8.dp)
                                        ) {
                                            Text("🧭 길안내", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Button(
                                            onClick = {
                                                onSelectForBooking(h)
                                                onDismiss()
                                            },
                                            modifier = Modifier.weight(1.2f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEA580C)),
                                            contentPadding = PaddingValues(vertical = 8.dp)
                                        ) {
                                            Text("🚗 동행 예약", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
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
}

@SuppressLint("MissingPermission")
private fun resolveBestUserLatLng(context: Context): Triple<Double, Double, Boolean> {
    val defaultBusan = Triple(35.1796, 129.0756, false)
    val fineGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val coarseGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (!fineGranted && !coarseGranted) return defaultBusan

    return try {
        val lm = (context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager) ?: return defaultBusan
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        var best: Location? = null
        for (p in providers) {
            val loc = try { lm.getLastKnownLocation(p) } catch (_: Exception) { null }
            if (loc != null && (best == null || loc.time > best.time)) {
                best = loc
            }
        }
        if (best != null && best.latitude != 0.0 && best.longitude != 0.0) {
            Triple(best.latitude, best.longitude, true)
        } else {
            defaultBusan
        }
    } catch (_: Exception) {
        defaultBusan
    }
}

/**
 * ⚖️ #7 반려동물 체중 변화 꺾은선 그래프(Canvas) & 병원 진료 타임라인 다이얼로그
 */
@Composable
fun PetWeightChartAndTimelineDialog(
    petName: String,
    currentWeightStr: String,
    bookingList: List<BookingItem>,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val uid = remember { PersistentStorageManager.loadUserId(context) }
    var activeSubTab by remember { mutableIntStateOf(0) } // 0: 체중 그래프, 1: 진료 타임라인
    var records by remember(petName) {
        mutableStateOf(PetHealthExtrasStore.loadWeightRecords(context, petName))
    }
    var weightInput by remember { mutableStateOf(currentWeightStr) }
    var noteInput by remember { mutableStateOf("") }

    LaunchedEffect(uid, petName) {
        if (uid.isNotBlank()) {
            AdminOpsSyncManager.restoreWeightRecordsFromCloud(context, uid) {
                records = PetHealthExtrasStore.loadWeightRecords(context, petName)
            }
        }
    }

    val medicalVisits = remember(bookingList.toList(), petName) {
        val filtered = bookingList.filter { it.petName.equals(petName, ignoreCase = true) || petName.isBlank() }
        filtered.ifEmpty { bookingList }
            .sortedByDescending { it.id }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFFFAF7F2),
            shadowElevation = 12.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 헤더
                Surface(color = Color(0xFF0F172A), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "⚖️ $petName 건강 체중 & 진료 타임라인",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp
                            )
                            Text(
                                "체중 추이 클라우드 자동 백업 • 완료된 동행 진료 자동 누적",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp
                            )
                        }
                        TextButton(onClick = onDismiss) {
                            Text("닫기 ✕", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // 상단 탭 전환
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("⚖️ 체중 변화 그래프 (${records.size})", "🏥 진료 타임라인 (${medicalVisits.size})").forEachIndexed { idx, label ->
                        val selected = activeSubTab == idx
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { activeSubTab = idx },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) Color(0xFF0284C7) else Color.White,
                            border = BorderStroke(1.dp, if (selected) Color(0xFF0284C7) else Color(0xFFCBD5E1))
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.White else Color(0xFF334155)
                                )
                            }
                        }
                    }
                }

                if (activeSubTab == 0) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 요약 스탯 카드
                        val latestWeight = records.lastOrNull()?.weightKg ?: (currentWeightStr.toDoubleOrNull() ?: 0.0)
                        val prevWeight = if (records.size >= 2) records[records.size - 2].weightKg else latestWeight
                        val diff = latestWeight - prevWeight
                        val minW = records.minOfOrNull { it.weightKg } ?: latestWeight
                        val maxW = records.maxOfOrNull { it.weightKg } ?: latestWeight

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("최근 측정 체중", fontSize = 11.5.sp, color = Color(0xFF64748B))
                                        Text(
                                            String.format(Locale.US, "%.2f kg", latestWeight),
                                            fontSize = 24.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF0F172A)
                                        )
                                    }
                                    val diffText = when {
                                        records.size < 2 -> "첫 기준 기록"
                                        diff > 0.01 -> String.format(Locale.US, "▲ +%.2fkg", diff)
                                        diff < -0.01 -> String.format(Locale.US, "▼ %.2fkg", diff)
                                        else -> "● 변화 없음"
                                    }
                                    val diffBg = when {
                                        diff > 0.01 -> Color(0xFFFEF3C7)
                                        diff < -0.01 -> Color(0xFFE0F2FE)
                                        else -> Color(0xFFECFDF5)
                                    }
                                    val diffFg = when {
                                        diff > 0.01 -> Color(0xFFB45309)
                                        diff < -0.01 -> Color(0xFF0369A1)
                                        else -> Color(0xFF047857)
                                    }
                                    Surface(shape = RoundedCornerShape(10.dp), color = diffBg) {
                                        Text(
                                            diffText,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = diffFg,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }

                                // Canvas 꺾은선 그래프
                                WeightLineChartCanvas(
                                    records = records,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(175.dp)
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "최소 ${String.format(Locale.US, "%.2f", minW)}kg",
                                        fontSize = 11.sp,
                                        color = Color(0xFF64748B)
                                    )
                                    Text(
                                        "최대 ${String.format(Locale.US, "%.2f", maxW)}kg",
                                        fontSize = 11.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                            }
                        }

                        // 새 체중 기록 입력 카드
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, Color(0xFFBAE6FD)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("➕ 오늘 체중 기록 추가", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color(0xFF0369A1))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = weightInput,
                                        onValueChange = { weightInput = it },
                                        label = { Text("체중 (kg)", fontSize = 11.5.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    OutlinedTextField(
                                        value = noteInput,
                                        onValueChange = { noteInput = it },
                                        label = { Text("메모 (사료변경/검진 등)", fontSize = 11.5.sp) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1.5f),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                }
                                Button(
                                    onClick = {
                                        val w = weightInput.trim().replace(",", ".").toDoubleOrNull()
                                        if (w == null || w <= 0.0 || w > 120.0) {
                                            Toast.makeText(context, "올바른 체중(kg) 숫자를 입력해 주세요. (예: 4.8)", Toast.LENGTH_SHORT).show()
                                        } else {
                                            records = PetHealthExtrasStore.addWeightRecord(context, petName, w, noteInput)
                                            noteInput = ""
                                            Toast.makeText(context, "⚖️ ${String.format(Locale.US, "%.2f", w)}kg 체중 기록이 저장되었습니다.", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                                ) {
                                    Text("체중 기록 저장 및 클라우드 백업", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // 상세 기록 리스트
                        Text("📋 측정 이력 (최신순)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF334155))
                        records.reversed().forEach { rec ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${rec.dateText}  •  ${String.format(Locale.US, "%.2f kg", rec.weightKg)}",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = Color(0xFF0F172A)
                                        )
                                        if (rec.note.isNotBlank()) {
                                            Text(rec.note, fontSize = 11.5.sp, color = Color(0xFF64748B))
                                        }
                                    }
                                    if (records.size > 1) {
                                        TextButton(
                                            onClick = {
                                                records = PetHealthExtrasStore.deleteWeightRecord(context, rec.id, petName)
                                            }
                                        ) {
                                            Text("삭제", color = Color(0xFFEF4444), fontSize = 11.5.sp)
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                } else {
                    // 🏥 진료 타임라인 탭
                    if (medicalVisits.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "아직 누적된 병원 동행 진료 내역이 없습니다.\n동행 예약 완료 시 진료 기록이 자동으로 쌓입니다.",
                                color = Color(0xFF64748B),
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(medicalVisits, key = { it.id }) { visit ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    // 좌측 타임라인 도트 + 라인
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(top = 6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(if (visit.isCompleted) Color(0xFF10B981) else Color(0xFF0284C7))
                                        )
                                        Box(
                                            modifier = Modifier
                                                .width(2.dp)
                                                .height(110.dp)
                                                .background(Color(0xFFCBD5E1))
                                        )
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = Color.White,
                                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                        modifier = Modifier.weight(1f)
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
                                                    visit.time.ifBlank { visit.id },
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF0284C7)
                                                )
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = if (visit.isCompleted) Color(0xFFDCFCE7) else Color(0xFFFEF3C7)
                                                ) {
                                                    Text(
                                                        if (visit.isCompleted) "✅ 진료 완료" else visit.status,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (visit.isCompleted) Color(0xFF166534) else Color(0xFF92400E),
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                "🏥 ${visit.hospitalName}",
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 14.5.sp,
                                                color = Color(0xFF0F172A)
                                            )
                                            if (visit.doctorNote.isNotBlank()) {
                                                Text(
                                                    "🩺 소견: ${visit.doctorNote}",
                                                    fontSize = 12.sp,
                                                    color = Color(0xFF334155),
                                                    lineHeight = 17.sp
                                                )
                                            }
                                            if (visit.prescription.isNotBlank()) {
                                                Text(
                                                    "💊 처방: ${visit.prescription}",
                                                    fontSize = 12.sp,
                                                    color = Color(0xFF047857),
                                                    lineHeight = 17.sp
                                                )
                                            }
                                            if (visit.doctorNote.isBlank() && visit.symptomNote.isNotBlank()) {
                                                Text(
                                                    "📝 방문 사유: ${visit.symptomNote}",
                                                    fontSize = 11.5.sp,
                                                    color = Color(0xFF64748B),
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (!visit.receiptImageUri.isNullOrBlank()) {
                                                    DocBadge("영수증 ✅")
                                                }
                                                if (!visit.clinicalNoteImageUri.isNullOrBlank()) {
                                                    DocBadge("소견서 ✅")
                                                }
                                                if (!visit.prescriptionImageUri.isNullOrBlank()) {
                                                    DocBadge("처방전 ✅")
                                                }
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                OutlinedButton(
                                                    onClick = { ReportShareHelper.sharePetInsuranceBundle(context, visit) },
                                                    modifier = Modifier.weight(1f),
                                                    shape = RoundedCornerShape(8.dp),
                                                    contentPadding = PaddingValues(vertical = 6.dp)
                                                ) {
                                                    Text("🧾 펫보험 묶음 공유", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                                }
                                                OutlinedButton(
                                                    onClick = { ReportShareHelper.saveAllInsuranceDocsToDevice(context, visit) },
                                                    modifier = Modifier.weight(1f),
                                                    shape = RoundedCornerShape(8.dp),
                                                    contentPadding = PaddingValues(vertical = 6.dp)
                                                ) {
                                                    Text("💾 서류 일괄 저장", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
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
        }
    }
}

@Composable
private fun DocBadge(text: String) {
    Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFECFDF5)) {
        Text(
            text,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF047857),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun WeightLineChartCanvas(
    records: List<WeightRecord>,
    modifier: Modifier = Modifier,
) {
    val displayRecords = remember(records) { records.takeLast(12) }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFF8FAFC))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (displayRecords.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "체중 기록을 추가하면 추이 그래프가 표시됩니다.",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp
                )
            }
        } else {
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val w = size.width
                val h = size.height
                val minVal = (displayRecords.minOf { it.weightKg } - 0.5).coerceAtLeast(0.0)
                val maxVal = displayRecords.maxOf { it.weightKg } + 0.5
                val range = (maxVal - minVal).coerceAtLeast(0.5)

                // 수평 가이드라인 3줄
                for (i in 0..2) {
                    val y = h * (i / 2f)
                    drawLine(
                        color = Color(0xFFE2E8F0),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.5f
                    )
                }

                val points = displayRecords.mapIndexed { idx, rec ->
                    val x = if (displayRecords.size == 1) w / 2f else (w * idx / (displayRecords.size - 1).toFloat())
                    val norm = ((rec.weightKg - minVal) / range).toFloat().coerceIn(0f, 1f)
                    val y = h - (norm * (h - 24f)) - 12f
                    Offset(x, y)
                }

                if (points.size >= 2) {
                    val fillPath = Path().apply {
                        moveTo(points.first().x, h)
                        points.forEach { lineTo(it.x, it.y) }
                        lineTo(points.last().x, h)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0x550284C7), Color(0x050284C7))
                        )
                    )

                    val linePath = Path().apply {
                        moveTo(points.first().x, points.first().y)
                        for (i in 1 until points.size) {
                            lineTo(points[i].x, points[i].y)
                        }
                    }
                    drawPath(
                        path = linePath,
                        color = Color(0xFF0284C7),
                        style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                points.forEachIndexed { idx, pt ->
                    val isLast = idx == points.lastIndex
                    drawCircle(
                        color = Color.White,
                        radius = if (isLast) 11f else 8f,
                        center = pt
                    )
                    drawCircle(
                        color = if (isLast) Color(0xFFEA580C) else Color(0xFF0284C7),
                        radius = if (isLast) 7f else 5f,
                        center = pt
                    )
                }
            }

            // 하단 날짜 축 (그래프 영역과 분리되어 점과 겹치지 않음)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    displayRecords.first().dateText,
                    fontSize = 9.5.sp,
                    color = Color(0xFF64748B)
                )
                if (displayRecords.size > 1) {
                    Text(
                        displayRecords.last().dateText,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFEA580C)
                    )
                }
            }
        }
    }
}
