package com.baldong.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.location.Geocoder
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.baldong.app.PersistentStorageManager
import com.baldong.app.data.model.BookingItem
import com.baldong.app.domain.HospitalDistanceEngine
import com.baldong.app.util.rememberCloudImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val VET_FEE_APPROVAL_OPTIONS = listOf(
    "📞 금액 무관 무조건 전화 후 진행",
    "💳 10만원 이내 바로 진행",
    "💳 20만원 이내 바로 진행",
    "💳 30만원 이내 바로 진행"
)

private val drivingRouteEstimateCache = java.util.concurrent.ConcurrentHashMap<String, HospitalDistanceEngine.RoundTripEstimate>()

/**
 * 📍 픽업 자택 주소 ↔ 선택 동물병원 카카오내비 추천경로 왕복 거리 & 10km 초과 사전 확정 거리요금 비동기 계산
 * - 1순위: 서버 Cloud Functions `estimateDrivingRoute` (카카오내비 추천경로 API → OSRM 실도로 자동 백업)
 * - 2순위: 오프라인/타임아웃 시 로컬 Geocoder + Haversine(×1.32) 안전 폴백
 */
suspend fun resolvePickupToHospitalEstimate(
    context: Context,
    pickupAddress: String,
    hospitalName: String,
    hospitalAddress: String = ""
): HospitalDistanceEngine.RoundTripEstimate? = withContext(Dispatchers.IO) {
    val cleanPickup = pickupAddress.trim()
    val cleanHospital = hospitalName.trim()
    val cleanHospitalAddr = hospitalAddress.trim()
    if (cleanPickup.isBlank() || cleanHospital.isBlank()) return@withContext null

    val cacheKey = "$cleanPickup|$cleanHospital|$cleanHospitalAddr"
    drivingRouteEstimateCache[cacheKey]?.let { return@withContext it }

    var pickupLatLng: Pair<Double, Double>? = null
    var isExactAddress = false

    // 1) 안드로이드 Geocoder로 도로명 주소 정밀 좌표 조회 시도
    try {
        if (Geocoder.isPresent()) {
            @Suppress("DEPRECATION")
            val results = Geocoder(context, Locale.KOREA).getFromLocationName(cleanPickup, 1)
            val first = results?.firstOrNull()
            if (first != null && first.latitude > 33.0 && first.longitude > 124.0) {
                pickupLatLng = first.latitude to first.longitude
                isExactAddress = true
            }
        }
    } catch (_: Exception) {}

    // 2) Geocoder 실패/오프라인 시 부산 16구·양산 권역 대표 좌표 폴백
    if (pickupLatLng == null) {
        pickupLatLng = HospitalDistanceEngine.resolveAddressFallbackLatLng(cleanPickup)
    }

    // 3) 병원 좌표 조회 (186개 제휴병원 + 커스텀 핀 우선, 미등록 병원은 Geocoder/권역 폴백)
    var hospitalLatLng = PersistentStorageManager.getHospitalLatLng(cleanHospital, cleanHospitalAddr)
    val isGenericDefault =
        kotlin.math.abs(hospitalLatLng.first - 35.1580) < 0.0005 &&
            kotlin.math.abs(hospitalLatLng.second - 129.0600) < 0.0005
    if (isGenericDefault) {
        try {
            if (Geocoder.isPresent()) {
                val query = if (cleanHospitalAddr.isNotBlank()) cleanHospitalAddr else "부산 $cleanHospital"
                @Suppress("DEPRECATION")
                val hRes = Geocoder(context, Locale.KOREA).getFromLocationName(query, 1)
                val firstH = hRes?.firstOrNull()
                if (firstH != null && firstH.latitude > 33.0 && firstH.longitude > 124.0) {
                    hospitalLatLng = firstH.latitude to firstH.longitude
                }
            }
        } catch (_: Exception) {}
        if (kotlin.math.abs(hospitalLatLng.first - 35.1580) < 0.0005 &&
            kotlin.math.abs(hospitalLatLng.second - 129.0600) < 0.0005
        ) {
            HospitalDistanceEngine.resolveAddressFallbackLatLng("$cleanHospital $cleanHospitalAddr")?.let {
                hospitalLatLng = it
            }
        }
    }

    // 4) 🚕 Cloud Functions 카카오내비 추천경로 조회 (카카오모빌리티 우선 → OSRM 실도로 자동 백업)
    val serverResp = try {
        com.baldong.app.data.firebase.BaldongCloudFunctionsClient.estimateDrivingRoute(
            pickupAddress = cleanPickup,
            pickupLat = pickupLatLng?.first ?: 0.0,
            pickupLng = pickupLatLng?.second ?: 0.0,
            hospitalName = cleanHospital,
            hospitalAddress = cleanHospitalAddr,
            hospitalLat = hospitalLatLng.first,
            hospitalLng = hospitalLatLng.second,
            isExactAddress = isExactAddress
        )
    } catch (_: Exception) {
        null
    }

    if (serverResp != null && serverResp.ok && serverResp.result != null) {
        val r = serverResp.result
        val oneWayKm = r.optDouble("oneWayRoadKm", -1.0)
        if (oneWayKm > 0.0) {
            val est = HospitalDistanceEngine.calculateFareFromOneWayKm(
                oneWayKmRaw = oneWayKm,
                estimatedOneWayMinutes = r.optInt("estimatedOneWayMinutes", 10),
                isExactAddress = r.optBoolean("isExactAddress", isExactAddress),
                isRealNavi = r.optBoolean("isRealNavi", true),
                sourceLabel = r.optString("sourceLabel", "카카오내비 추천 경로 기준").ifBlank { "카카오내비 추천 경로 기준" },
                estimatedRoundTripToll = r.optInt("estimatedRoundTripToll", 0)
            )
            if (drivingRouteEstimateCache.size > 150) drivingRouteEstimateCache.clear()
            drivingRouteEstimateCache[cacheKey] = est
            return@withContext est
        }
    }

    val resolvedPickup = pickupLatLng ?: return@withContext null
    HospitalDistanceEngine.estimateRoundTripDistanceAndFare(
        pickupLat = resolvedPickup.first,
        pickupLng = resolvedPickup.second,
        hospitalLat = hospitalLatLng.first,
        hospitalLng = hospitalLatLng.second,
        isExactAddress = isExactAddress
    )
}

/**
 * 🚕 예약 전 카카오내비 실도로 이동거리 & 10km 초과 사전 확정 거리요금 실시간 미리보기 카드
 */
@Composable
fun DistanceFarePreviewCard(
    estimate: HospitalDistanceEngine.RoundTripEstimate?,
    pickupAddress: String,
    hospitalName: String,
    modifier: Modifier = Modifier
) {
    val nf = remember { NumberFormat.getNumberInstance(Locale.KOREA) }
    val hasPickup = pickupAddress.trim().isNotBlank()
    val hasSurcharge = estimate != null && estimate.distanceSurcharge > 0

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFFFFBEB),
        border = BorderStroke(
            1.3.dp,
            if (hasSurcharge) Color(0xFFF59E0B) else Color(0xFFFCD34D)
        )
    ) {
        Column(
            modifier = Modifier.padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("🚕", fontSize = 15.sp)
                    Text(
                        if (estimate?.isRealNavi == true) "카카오내비 실도로 · 사전 확정" else "카카오내비 거리요금 자동 계산",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.5.sp,
                        color = Color(0xFF78350F)
                    )
                }
                if (estimate != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (hasSurcharge) Color(0xFF191919) else Color(0xFF059669)
                    ) {
                        Text(
                            text = if (hasSurcharge) "+${nf.format(estimate.distanceSurcharge)}원 확정" else "거리 무료",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (hasSurcharge) Color(0xFFFEE500) else Color.White,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (!hasPickup) {
                Text(
                    "픽업 도로명 주소를 입력하시면 선택 병원(${hospitalName.ifBlank { "동물병원" }})까지의 카카오내비 추천경로 왕복 거리와 사전 확정 거리요금이 자동으로 계산됩니다.",
                    fontSize = 11.sp,
                    color = Color(0xFF92400E),
                    lineHeight = 15.5.sp
                )
            } else if (estimate == null) {
                Text(
                    "🚕 픽업지 ↔ ${hospitalName.ifBlank { "선택 병원" }} 카카오내비 추천경로 거리를 조회 중입니다...",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF92400E)
                )
            } else {
                HorizontalDivider(color = Color(0xFFFDE68A))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "편도 ${String.format(Locale.US, "%.1f", estimate.oneWayRoadKm)}km (약 ${estimate.estimatedOneWayMinutes}분)",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF334155)
                    )
                    Text(
                        "왕복 총 ${String.format(Locale.US, "%.1f", estimate.roundTripRoadKm)}km",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF191919)
                    )
                }
                if (hasSurcharge) {
                    Text(
                        "• 왕복 10.0km 무료 초과 ${String.format(Locale.US, "%.1f", estimate.excessKm)}km × 850원 = +${nf.format(estimate.distanceSurcharge)}원 사전 확정",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFFB45309),
                        lineHeight = 15.5.sp
                    )
                } else {
                    Text(
                        "• 왕복 총 10.0km 이내 무료 구간으로 추가 거리요금이 발생하지 않습니다.",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF047857),
                        lineHeight = 15.5.sp
                    )
                }

                // 안심 확정 2대 보장 화이트 박스 (교통체증/우회 추가금 0원 · 시내 통행료 0원)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(9.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFFDE68A))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            "✓ 운행 중 교통체증·우회 추가 거리요금 0원",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF047857)
                        )
                        Text(
                            "✓ 부산·양산 유료도로 통행료 0원 (회사 부담)",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF047857)
                        )
                    }
                }

                Text(
                    if (estimate.isRealNavi) {
                        "※ ${estimate.sourceLabel} 예약 시 사전 확정 (운행 중 교통체증·우회 발생 시 추가 청구 없음)"
                    } else if (estimate.isExactAddress) {
                        "※ 오프라인 도로명 주소 추정 거리이며, 온라인 연결 시 카카오내비 추천경로로 자동 확정됩니다."
                    } else {
                        "※ 오프라인 지역 권역 추정 거리이며, 온라인 연결 시 카카오내비 추천경로로 자동 확정됩니다."
                    },
                    fontSize = 9.8.sp,
                    color = Color(0xFF78350F).copy(alpha = 0.8f),
                    lineHeight = 13.5.sp
                )
            }
        }
    }
}

/**
 * ✍️ 손가락 드로잉 경로를 경량 PNG Base64 Data URL(~4~8KB)로 렌더링
 */
private fun renderSignatureStrokesToDataUrl(
    strokes: List<List<Offset>>,
    canvasSize: IntSize
): String {
    if (strokes.isEmpty() || canvasSize.width <= 0 || canvasSize.height <= 0) return ""
    val targetW = 420
    val targetH = 160
    val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    canvas.drawColor(android.graphics.Color.WHITE)

    val paint = Paint().apply {
        color = android.graphics.Color.parseColor("#0F172A")
        strokeWidth = 5.5f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        isAntiAlias = true
    }

    val sx = targetW.toFloat() / canvasSize.width.toFloat()
    val sy = targetH.toFloat() / canvasSize.height.toFloat()

    strokes.forEach { pts ->
        if (pts.size == 1) {
            val p = pts.first()
            canvas.drawCircle(p.x * sx, p.y * sy, 2.8f, paint)
        } else if (pts.size >= 2) {
            val path = android.graphics.Path()
            path.moveTo(pts.first().x * sx, pts.first().y * sy)
            for (i in 1 until pts.size) {
                path.lineTo(pts[i].x * sx, pts[i].y * sy)
            }
            canvas.drawPath(path, paint)
        }
    }

    val baos = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.PNG, 90, baos)
    if (!bmp.isRecycled) bmp.recycle()
    val base64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    return "data:image/png;base64,$base64"
}

/**
 * 📋 병원 대리 수속 위임장 + 진료비 사전 승인 상한 동의 + 보호자 전자서명 패드 카드
 */
@Composable
fun ProxyAuthorizationConsentCard(
    ownerName: String,
    petName: String,
    hospitalName: String,
    vetFeeApprovalLimit: String,
    onVetFeeApprovalLimitChange: (String) -> Unit,
    proxyConsentAgreed: Boolean,
    onProxyConsentAgreedChange: (Boolean) -> Unit,
    signatureDataUrl: String,
    onSignatureChanged: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var activeStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var padSize by remember { mutableStateOf(IntSize.Zero) }
    val hasSignature = signatureDataUrl.isNotBlank() || strokes.isNotEmpty()

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFAF5FF)),
        border = BorderStroke(1.2.dp, Color(0xFFD8B4FE))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("📋", fontSize = 16.sp)
                    Text(
                        "병원 대리 수속 위임장 · 진료비 동의",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        color = Color(0xFF581C87)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (proxyConsentAgreed && hasSignature) Color(0xFFDCFCE7) else Color(0xFFFEE2E2)
                ) {
                    Text(
                        text = if (proxyConsentAgreed && hasSignature) "서명 완료" else "필수",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (proxyConsentAgreed && hasSignature) Color(0xFF15803D) else Color(0xFFB91C1C),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            HorizontalDivider(color = Color(0xFFE9D5FF))

            // 1. 병원 진료비 사전 승인 상한 선택
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "1. 동물병원 검사·진료비 사전 승인 기준 선택",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF6B21A8)
                )
                Text(
                    "수의사 권유로 추가 검사·처치가 필요할 때, 가드가 어느 선까지 즉시 동의·진행할지 선택해 주세요.",
                    fontSize = 10.5.sp,
                    color = Color(0xFF7E22CE),
                    lineHeight = 14.sp
                )
                VET_FEE_APPROVAL_OPTIONS.chunked(2).forEach { rowOpts ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowOpts.forEach { opt ->
                            val selected = vetFeeApprovalLimit == opt
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onVetFeeApprovalLimitChange(opt) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) Color(0xFF7C3AED) else Color.White,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) Color(0xFF6D28D9) else Color(0xFFD8B4FE)
                                )
                            ) {
                                Text(
                                    text = opt,
                                    fontSize = 10.5.sp,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = if (selected) Color.White else Color(0xFF4C1D95),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }
            }

            // 2. 대리 진료·수속 위임 조항 & 필수 동의 체크박스
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onProxyConsentAgreedChange(!proxyConsentAgreed) },
                shape = RoundedCornerShape(8.dp),
                color = Color.White,
                border = BorderStroke(
                    1.dp,
                    if (proxyConsentAgreed) Color(0xFF7C3AED) else Color(0xFFE9D5FF)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Checkbox(
                        checked = proxyConsentAgreed,
                        onCheckedChange = onProxyConsentAgreedChange,
                        modifier = Modifier.size(22.dp),
                        colors = CheckboxDefaults.colors(checkedColor = Color(0xFF7C3AED))
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "[필수] 동물병원 대리 수속·진료 동행 위임 동의",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF3B0764)
                        )
                        Text(
                            "보호자(${ownerName.ifBlank { "보호자님" }})는 발자국동행 담당 케어가드에게 '${petName.ifBlank { "반려동물" }}'의 ${hospitalName.ifBlank { "동물병원" }} 접수·문진 전달·수의사 소견 청취·처방약/서류 수령 대행을 위임하며, 선택한 진료비 승인 기준(${vetFeeApprovalLimit})에 동의합니다. (마취·수술 동의는 보호자 직접 유선 확인 필수)",
                            fontSize = 10.2.sp,
                            color = Color(0xFF475569),
                            lineHeight = 14.5.sp
                        )
                    }
                }
            }

            // 3. 손가락 자필 전자서명 패드
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "2. 보호자 자필 전자서명 (병원 데스크 제시용)",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF6B21A8)
                    )
                    if (hasSignature) {
                        TextButton(
                            onClick = {
                                strokes.clear()
                                activeStroke = emptyList()
                                onSignatureChanged("")
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(26.dp)
                        ) {
                            Text("🔄 다시 서명", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White)
                        .border(
                            width = 1.5.dp,
                            color = if (hasSignature) Color(0xFF7C3AED) else Color(0xFFCBD5E1),
                            shape = RoundedCornerShape(10.dp)
                        )
                        .onSizeChanged { padSize = it }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                down.consume()
                                val current = mutableListOf(down.position)
                                activeStroke = current.toList()
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull() ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    change.consume()
                                    val pos = change.position
                                    if (pos.x in 0f..size.width.toFloat() && pos.y in 0f..size.height.toFloat()) {
                                        current.add(pos)
                                        activeStroke = current.toList()
                                    }
                                }
                                if (current.isNotEmpty()) {
                                    strokes.add(current.toList())
                                    activeStroke = emptyList()
                                    val encoded = renderSignatureStrokesToDataUrl(strokes.toList(), padSize)
                                    if (encoded.isNotBlank()) {
                                        onSignatureChanged(encoded)
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (strokes.isEmpty() && activeStroke.isEmpty() && signatureDataUrl.isBlank()) {
                        Text(
                            "✍️ 이 영역에 손가락으로 보호자님 성함을 서명해 주세요",
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    } else if (strokes.isEmpty() && activeStroke.isEmpty() && signatureDataUrl.isNotBlank()) {
                        val savedBmp = rememberCloudImageBitmap(signatureDataUrl)
                        if (savedBmp != null) {
                            Image(
                                bitmap = savedBmp.asImageBitmap(),
                                contentDescription = "저장된 보호자 서명",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit
                            )
                        }
                    }

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val all = if (activeStroke.isNotEmpty()) strokes + listOf(activeStroke) else strokes.toList()
                        all.forEach { pts ->
                            if (pts.size == 1) {
                                drawCircle(Color(0xFF0F172A), radius = 3f, center = pts.first())
                            } else if (pts.size >= 2) {
                                val path = Path().apply {
                                    moveTo(pts.first().x, pts.first().y)
                                    for (i in 1 until pts.size) {
                                        lineTo(pts[i].x, pts[i].y)
                                    }
                                }
                                drawPath(
                                    path = path,
                                    color = Color(0xFF0F172A),
                                    style = Stroke(
                                        width = 5f,
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 🏛️ 동물병원 데스크 제시용 공식 「대리 수속·진료 동행 위임장」 모달 (가드·보호자 공용)
 */
@Composable
fun ProxyAuthorizationCertificateDialog(
    booking: BookingItem,
    onDismiss: () -> Unit
) {
    val sigBitmap = rememberCloudImageBitmap(booking.proxySignatureDataUrl.ifBlank { null })
    val signedDateText = remember(booking.proxySignedAt, booking.createdAt) {
        val ts = if (booking.proxySignedAt > 0L) booking.proxySignedAt else booking.createdAt
        if (ts > 0L) {
            SimpleDateFormat("yyyy년 MM월 dd일 HH:mm", Locale.KOREA).format(Date(ts))
        } else {
            "예약 접수 시 전자서명 완료"
        }
    }
    val feeLimitText = booking.vetFeeApprovalLimit.ifBlank { "📞 금액 무관 무조건 전화 후 진행" }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.86f),
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            shadowElevation = 10.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 상단 공식 문서 헤더
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1E1B4B))
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            "BALDONG · 발자국동행 공식 위임 문서",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFA5B4FC)
                        )
                        Text(
                            "📋 동물병원 대리 수속 · 진료 동행 위임장",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Text(
                            "접수번호: ${booking.id} · 병원 데스크 제시용",
                            fontSize = 10.5.sp,
                            color = Color(0xFFE0E7FF)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 진료비 사전 승인 상한 강조 배너
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFFFBEB),
                        border = BorderStroke(1.5.dp, Color(0xFFF59E0B))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "💰 보호자 진료비 사전 승인 기준",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF92400E)
                            )
                            Text(
                                feeLimitText,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFB45309)
                            )
                            Text(
                                "※ 위 기준 초과 진료·마취·수술이 필요한 경우 보호자(${booking.ownerPhone.ifBlank { booking.ownerName }})에게 직접 유선 확인 후 진행해 주세요.",
                                fontSize = 10.5.sp,
                                color = Color(0xFF78350F),
                                lineHeight = 14.5.sp
                            )
                        }
                    }

                    // 위임인 / 수임인 / 반려동물 정보 표
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("1. 위임 당사자 및 진료 대상 정보", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFF0F172A))
                            HorizontalDivider(color = Color(0xFFE2E8F0))
                            Text("• 위임인 (보호자): ${booking.ownerName}", fontSize = 12.sp, color = Color(0xFF1E293B), fontWeight = FontWeight.SemiBold)
                            if (booking.ownerPhone.isNotBlank()) {
                                Text("• 보호자 연락처: ${booking.ownerPhone}", fontSize = 12.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                            }
                            Text("• 반려동물: ${booking.petName} (${booking.species})", fontSize = 12.sp, color = Color(0xFF1E293B))
                            Text("• 방문 동물병원: ${booking.hospitalName}", fontSize = 12.sp, color = Color(0xFF0F172A), fontWeight = FontWeight.Bold)
                            Text("• 수임인 (담당 가드): ${booking.assignedGuardName.ifBlank { "발자국동행 전담 케어가드" }}", fontSize = 12.sp, color = Color(0xFF1E293B))
                            Text("• 배차 차량: ${booking.vehicleInfo}", fontSize = 11.5.sp, color = Color(0xFF475569))
                        }
                    }

                    // 위임 범위
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF0F9FF),
                        border = BorderStroke(1.dp, Color(0xFFBAE6FD))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("2. 위임 권한 및 진료비 수납 원칙", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFF0369A1))
                            Text(
                                "위 보호자는 발자국동행 소속 전담 케어가드에게 해당 반려동물의 ① 병원 접수 및 문진 전달 ② 수의사 진료 소견 청취·기록 ③ 처방약·진단서·영수증 수령 ④ 안전 귀가 인계를 정식으로 위임합니다.\n\n※ 동물병원 진료비는 병원 데스크에서 보호자님께 직접 전화/문자 결제로 수납합니다.",
                                fontSize = 11.sp,
                                color = Color(0xFF1E3A8A),
                                lineHeight = 16.sp
                            )
                        }
                    }

                    // 자필 전자서명 영역
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White,
                        border = BorderStroke(1.2.dp, Color(0xFFCBD5E1))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "위 내용에 동의하며 보호자 본인이 직접 전자서명하였습니다.",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF334155)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(100.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFFF8FAFC))
                                    .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (sigBitmap != null) {
                                    Image(
                                        bitmap = sigBitmap.asImageBitmap(),
                                        contentDescription = "보호자 자필 전자서명",
                                        modifier = Modifier.fillMaxSize().padding(6.dp),
                                        contentScale = ContentScale.Fit
                                    )
                                } else {
                                    Text(
                                        if (booking.proxyConsentAgreed) "✅ 전자 위임 동의 완료 (서명 이미지 없음)" else "서명 미등록 오더",
                                        fontSize = 11.5.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                            }
                            Text(
                                "서명 일시: $signedDateText",
                                fontSize = 10.5.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                    }
                }

                // 하단 닫기 버튼
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFFF8FAFC),
                    shadowElevation = 4.dp
                ) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E1B4B))
                    ) {
                        Text("확인 및 닫기", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                    }
                }
            }
        }
    }
}

/**
 * 🔐 도어락 비밀번호 출입 보안 유의사항·면책 고지 및 고객 자필 전자 서명 다이얼로그
 */
@Composable
fun DoorlockSecurityAgreementDialog(
    ownerName: String,
    initialAgreed: Boolean = false,
    initialSignatureDataUrl: String = "",
    onCancel: () -> Unit,
    onConfirm: (signatureDataUrl: String) -> Unit
) {
    var agreed by remember { mutableStateOf(initialAgreed) }
    var strokes by remember { mutableStateOf<List<List<Offset>>>(emptyList()) }
    var currentStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var preservedSignatureUrl by remember { mutableStateOf(initialSignatureDataUrl) }
    val preservedBitmap = rememberCloudImageBitmap(preservedSignatureUrl)

    val hasSignature = strokes.isNotEmpty() || preservedSignatureUrl.isNotBlank()
    val canConfirm = agreed && hasSignature

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.93f)
                .heightIn(max = 680.dp),
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            shadowElevation = 10.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 상단 보안 경고 헤더
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF991B1B))
                        .padding(horizontal = 18.dp, vertical = 15.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "🔐 도어락 출입 보안 유의사항 및 면책 동의",
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Text(
                            text = "배차 종료 즉시 자택 도어락 비밀번호 변경 필수 안내",
                            fontSize = 11.5.sp,
                            color = Color(0xFFFECACA),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // 본문 스크롤 영역
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 핵심 경고 안내 카드
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFEF2F2),
                        border = BorderStroke(1.2.dp, Color(0xFFFCA5A5))
                    ) {
                        Column(
                            modifier = Modifier.padding(13.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "⚠️ 도어락 비밀번호 이용 전 반드시 확인해 주세요",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF991B1B)
                            )
                            Text(
                                text = "1. 배차 종료 즉시 비밀번호 변경 의무\n동행 배차가 종료되는 즉시, 고객님께서는 반드시 자택 도어락 비밀번호를 변경(또는 일회용 임시 비밀번호 삭제)해 주셔야 합니다.",
                                fontSize = 11.5.sp,
                                color = Color(0xFF7F1D1D),
                                lineHeight = 16.5.sp
                            )
                            Text(
                                text = "2. 암호화 1회 열람 및 자동 영구 파기\n입력하신 공동현관 및 자택 도어락 비밀번호는 암호화되어 배정된 담당 가드에게만 픽업 시 1회성으로 열람되며, 배차 완료 즉시 서버에서 영구 파기됩니다.",
                                fontSize = 11.5.sp,
                                color = Color(0xFF7F1D1D),
                                lineHeight = 16.5.sp
                            )
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, Color(0xFFFECACA))
                            ) {
                                Text(
                                    text = "3. 비밀번호 미변경 시 회사 면책 안내\n배차(동행 서비스)가 종료된 이후 도어락 비밀번호를 변경하지 않아 추후 발생하는 보안 사고 및 일체의 문제·손해에 대하여 당사(발자국동행)는 민·형사상 책임을 지지 않습니다.",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFB91C1C),
                                    lineHeight = 17.sp,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }

                    // 필수 동의 체크박스
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { agreed = !agreed },
                        shape = RoundedCornerShape(10.dp),
                        color = if (agreed) Color(0xFFF0FDF4) else Color(0xFFF8FAFC),
                        border = BorderStroke(
                            1.2.dp,
                            if (agreed) Color(0xFF22C55E) else Color(0xFFCBD5E1)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(
                                checked = agreed,
                                onCheckedChange = { agreed = it },
                                colors = CheckboxDefaults.colors(checkedColor = Color(0xFF15803D))
                            )
                            Text(
                                text = "배차 종료 즉시 도어락 비밀번호를 변경할 것과, 미변경 시 발생하는 추후 문제에 대해 회사(발자국동행)가 책임지지 않음을 확인하고 동의합니다. (필수)",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (agreed) Color(0xFF14532D) else Color(0xFF334155),
                                lineHeight = 16.sp
                            )
                        }
                    }

                    // 고객 자필 전자 서명란
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "✍️ 고객 자필 전자 서명 (필수)",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF0F172A)
                                )
                                Text(
                                    text = "서명자: ${ownerName.ifBlank { "보호자 고객" }} · 동의 일시 자동 기록",
                                    fontSize = 10.5.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                            TextButton(
                                onClick = {
                                    strokes = emptyList()
                                    currentStroke = emptyList()
                                    preservedSignatureUrl = ""
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                            ) {
                                Text("지우기", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White)
                                .border(
                                    width = 1.5.dp,
                                    color = if (hasSignature) Color(0xFF16A34A) else Color(0xFF94A3B8),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .onSizeChanged { canvasSize = it }
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        down.consume()
                                        preservedSignatureUrl = ""
                                        var activePoints = listOf(down.position)
                                        currentStroke = activePoints
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull() ?: break
                                            if (change.pressed) {
                                                change.consume()
                                                activePoints = activePoints + change.position
                                                currentStroke = activePoints
                                            } else {
                                                break
                                            }
                                        }
                                        if (activePoints.isNotEmpty()) {
                                            strokes = strokes + listOf(activePoints)
                                        }
                                        currentStroke = emptyList()
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (strokes.isEmpty() && currentStroke.isEmpty() && preservedBitmap != null) {
                                Image(
                                    bitmap = preservedBitmap.asImageBitmap(),
                                    contentDescription = "기존 고객 전자 서명",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(8.dp),
                                    contentScale = ContentScale.Fit
                                )
                            } else if (strokes.isEmpty() && currentStroke.isEmpty()) {
                                Text(
                                    text = "여기에 손가락으로 고객 성함을 서명해 주세요",
                                    fontSize = 12.sp,
                                    color = Color(0xFF94A3B8),
                                    textAlign = TextAlign.Center
                                )
                            }

                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val allStrokes = if (currentStroke.isNotEmpty()) strokes + listOf(currentStroke) else strokes
                                allStrokes.forEach { pts ->
                                    if (pts.size == 1) {
                                        drawCircle(
                                            color = Color(0xFF0F172A),
                                            radius = 3.2f,
                                            center = pts.first()
                                        )
                                    } else if (pts.size >= 2) {
                                        val path = Path().apply {
                                            moveTo(pts.first().x, pts.first().y)
                                            for (i in 1 until pts.size) {
                                                lineTo(pts[i].x, pts[i].y)
                                            }
                                        }
                                        drawPath(
                                            path = path,
                                            color = Color(0xFF0F172A),
                                            style = Stroke(
                                                width = 5.5f,
                                                cap = StrokeCap.Round,
                                                join = StrokeJoin.Round
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 하단 액션 버튼 영역
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFFF8FAFC),
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("취소", fontWeight = FontWeight.Bold, color = Color(0xFF475569))
                        }
                        Button(
                            onClick = {
                                val rendered = if (strokes.isNotEmpty()) {
                                    renderSignatureStrokesToDataUrl(strokes, canvasSize)
                                } else {
                                    preservedSignatureUrl
                                }
                                if (rendered.isNotBlank()) {
                                    onConfirm(rendered)
                                }
                            },
                            enabled = canConfirm,
                            modifier = Modifier.weight(1.6f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFB91C1C),
                                disabledContainerColor = Color(0xFFCBD5E1)
                            )
                        ) {
                            Text("동의 및 서명 완료", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}
