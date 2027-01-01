package com.baldong.app.ui.components

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.core.graphics.toColorInt
import com.baldong.app.data.model.BookingItem
import com.baldong.app.domain.BookingPricingEngine
import com.baldong.app.util.ReportShareHelper
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SettlementReceiptLine(
    val label: String,
    val value: String,
    val highlightColorHex: String? = null,
    val isSubtle: Boolean = false
)

object TransparentReceiptFormatter {
    private fun fmtWon(amount: Int): String {
        val nf = NumberFormat.getNumberInstance(Locale.KOREA)
        return "${nf.format(amount)}원"
    }

    fun inferBaseTrimPrice(serviceTrim: String): Int = when {
        serviceTrim.contains("긴급") -> 59_000
        serviceTrim.contains("당일") || serviceTrim.contains("미예약") -> 42_000
        else -> 35_000
    }

    fun buildBreakdownLines(booking: BookingItem): List<SettlementReceiptLine> {
        val lines = mutableListOf<SettlementReceiptLine>()
        val basePrice = inferBaseTrimPrice(booking.serviceTrim)
        val trimShort = when {
            booking.serviceTrim.contains("긴급") -> "긴급 출동 동행"
            booking.serviceTrim.contains("당일") || booking.serviceTrim.contains("미예약") -> "당일 미예약 동행"
            else -> "예약 진료 동행"
        }
        lines += SettlementReceiptLine("기본 동행 요금 ($trimShort)", fmtWon(basePrice))

        if (booking.waitingPackageHours > 0) {
            val pkgFee = BookingPricingEngine.waitingPackagePrice(booking.waitingPackageHours)
            lines += SettlementReceiptLine(
                "대기시간 패키지 (총 ${booking.waitingPackageHours}시간)",
                "+${fmtWon(pkgFee)}"
            )
        } else {
            lines += SettlementReceiptLine("병원 진료 대기 (기본 30분)", "0원 (무료 포함)", isSubtle = true)
        }

        if (booking.estimatedRoundTripKm > 0.0 || booking.distanceSurcharge > 0) {
            val kmLabel = if (booking.estimatedRoundTripKm > 0.0) {
                String.format(Locale.US, "왕복 %.1fkm", booking.estimatedRoundTripKm)
            } else {
                "10km 초과 구간"
            }
            val distVal = if (booking.distanceSurcharge > 0) {
                "+${fmtWon(booking.distanceSurcharge)}"
            } else {
                "0원 (10km 무료)"
            }
            lines += SettlementReceiptLine(
                "🚕 카카오내비 기준 거리 ($kmLabel)",
                distVal,
                highlightColorHex = if (booking.distanceSurcharge > 0) "#C2410C" else "#15803D"
            )
        } else {
            lines += SettlementReceiptLine("🚕 카카오내비 거리 (기본 왕복 10km)", "0원 (무료 포함)", highlightColorHex = "#15803D")
        }

        lines += SettlementReceiptLine(
            "🛣️ 부산·양산 시내 유료도로 통행료",
            "0원 (회사 부담)",
            highlightColorHex = "#15803D"
        )

        if (booking.multiPetDiscountAmount > 0) {
            lines += SettlementReceiptLine(
                "다견·다묘 동반 추가",
                "+${fmtWon(booking.multiPetDiscountAmount)}",
                highlightColorHex = "#7C3AED"
            )
        }
        val weightSurchargeMatch = Regex("""체중구간\(([^)]*)\):\s*\+([\d,]+)원""").find(booking.symptomNote)
        if (weightSurchargeMatch != null) {
            val weightLabel = weightSurchargeMatch.groupValues[1].trim()
            val weightFeeStr = weightSurchargeMatch.groupValues[2].trim()
            lines += SettlementReceiptLine(
                "체중 구간 추가 ($weightLabel)",
                "+${weightFeeStr}원",
                highlightColorHex = "#D97706"
            )
        }
        if (booking.usedPoints > 0) {
            val nf = NumberFormat.getNumberInstance(Locale.KOREA)
            lines += SettlementReceiptLine(
                "적립 포인트 사용",
                "-${nf.format(booking.usedPoints)}P",
                highlightColorHex = "#0369A1"
            )
        }
        if (!booking.couponId.isNullOrBlank()) {
            lines += SettlementReceiptLine(
                "이벤트 할인 쿠폰",
                "쿠폰 할인 적용됨",
                highlightColorHex = "#0369A1"
            )
        }
        if (booking.extraFeeAmount > 0) {
            val paidTag = if (booking.extraFeePaid) "결제완료" else "정산대기"
            val reason = booking.extraFeeReason.ifBlank { "현장 대기/거리 추가 정산" }.take(24)
            lines += SettlementReceiptLine(
                "추가 정산 ($reason · $paidTag)",
                "+${fmtWon(booking.extraFeeAmount)}",
                highlightColorHex = "#B91C1C"
            )
        }
        return lines
    }

    fun renderReceiptPngBitmap(booking: BookingItem): Bitmap {
        val width = 1080
        val lines = buildBreakdownLines(booking)
        val height = 1080 + (lines.size * 68)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor("#F8FAFC".toColorInt())

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = "#FFFFFF".toColorInt() }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#E2E8F0".toColorInt()
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        val cardRect = RectF(44f, 44f, width - 44f, height - 44f)
        canvas.drawRoundRect(cardRect, 36f, 36f, cardPaint)
        canvas.drawRoundRect(cardRect, 36f, 36f, borderPaint)

        // 상단 헤더 밴드
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = "#0F172A".toColorInt() }
        canvas.drawRoundRect(RectF(44f, 44f, width - 44f, 250f), 36f, 36f, headerPaint)
        canvas.drawRect(44f, 190f, width - 44f, 250f, headerPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#FFFFFF".toColorInt()
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#BAE6FD".toColorInt()
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("발자국동행 투명 정산 영수증", 92f, 134f, titlePaint)
        canvas.drawText("카카오내비 추천 경로 기준 · 시내 통행료 0원 (회사 부담)", 92f, 188f, subHeaderPaint)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#64748B".toColorInt()
            textSize = 28f
        }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#0F172A".toColorInt()
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#E2E8F0".toColorInt()
            strokeWidth = 2f
        }

        var y = 320f
        val guardName = booking.assignedGuardName.ifBlank {
            ReportShareHelper.extractAssignedGuardName(booking.vehicleInfo)
        }
        val metaPairs = listOf(
            "오더 번호" to booking.id,
            "이용 일시" to booking.time.ifBlank { SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.KOREA).format(Date()) },
            "반려동물" to "${booking.petName} (${booking.species})",
            "방문 병원" to booking.hospitalName,
            "담당 가드" to guardName,
            "진행 상태" to booking.status
        )
        metaPairs.forEach { (k, v) ->
            canvas.drawText(k, 92f, y, labelPaint)
            canvas.drawText(v.take(28), width - 92f, y, valPaint)
            y += 54f
        }

        y += 16f
        canvas.drawLine(92f, y, width - 92f, y, dividerPaint)
        y += 58f

        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#0369A1".toColorInt()
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("상세 요금 정산 내역", 92f, y, sectionPaint)
        y += 56f

        lines.forEach { line ->
            val leftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (line.isSubtle) "#64748B".toColorInt() else "#1E293B".toColorInt()
                textSize = 28f
                typeface = Typeface.create(Typeface.DEFAULT, if (line.isSubtle) Typeface.NORMAL else Typeface.BOLD)
            }
            val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (line.highlightColorHex ?: "#0F172A").toColorInt()
                textSize = 29f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText(line.label.take(30), 92f, y, leftPaint)
            canvas.drawText(line.value, width - 92f, y, rightPaint)
            y += 62f
        }

        y += 12f
        val totalBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = "#F0F9FF".toColorInt() }
        val totalBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#7DD3FC".toColorInt()
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(RectF(84f, y, width - 84f, y + 124f), 22f, 22f, totalBoxPaint)
        canvas.drawRoundRect(RectF(84f, y, width - 84f, y + 124f), 22f, 22f, totalBorderPaint)

        val totalLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#0C4A6E".toColorInt()
            textSize = 32f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val totalValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#0284C7".toColorInt()
            textSize = 40f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("최종 결제 금액", 116f, y + 76f, totalLabelPaint)
        canvas.drawText(booking.estimatedPrice, width - 116f, y + 78f, totalValPaint)

        y += 174f
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#64748B".toColorInt()
            textSize = 23f
        }
        canvas.drawText("• 거리 요금 기준: 카카오내비 추천 경로 왕복 10km 무료 · 초과 1km당 850원 (100원 단위 반올림)", 92f, y, footerPaint)
        canvas.drawText("• 유료도로 통행료: 부산·양산 시내 유료도로 통행료 전액 회사 부담 (고객 부담 0원)", 92f, y + 38f, footerPaint)
        canvas.drawText("발자국동행(Baldong) · www.baldong.com", 92f, y + 84f, footerPaint)

        return bmp
    }

    fun shareReceiptPng(context: Context, booking: BookingItem) {
        try {
            val bmp = renderReceiptPngBitmap(booking)
            val reportsDir = File(context.cacheDir, "reports").apply { if (!exists()) mkdirs() }
            val safePet = booking.petName.replace(Regex("[^a-zA-Z0-9가-힣_]"), "").ifBlank { "pet" }
            val pngFile = File(reportsDir, "발자국동행_투명정산영수증_${safePet}_${System.currentTimeMillis()}.png")
            FileOutputStream(pngFile).use { fos ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            bmp.recycle()

            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, pngFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "[발자국동행] ${booking.petName} 투명 정산 영수증")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "🧾 [발자국동행 투명 정산 영수증]\n반려동물: ${booking.petName} / 병원: ${booking.hospitalName}\n결제 금액: ${booking.estimatedPrice} (카카오내비 추천 경로 기준 · 시내 통행료 0원 회사 부담)"
                )
                clipData = ClipData.newRawUri("발자국동행 정산 영수증", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "🧾 투명 정산 영수증(PNG) 공유")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(chooser)
        } catch (e: Exception) {
            Toast.makeText(context, "영수증 이미지 공유 실패: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun saveReceiptPngToGallery(context: Context, booking: BookingItem) {
        val bmp = renderReceiptPngBitmap(booking)
        try {
            ReportShareHelper.saveBitmapToGallery(context, bmp, "투명정산영수증_${booking.petName}")
        } finally {
            bmp.recycle()
        }
    }
}

@Composable
fun TransparentSettlementReceiptDialog(
    booking: BookingItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lines = TransparentReceiptFormatter.buildBreakdownLines(booking)
    val guardName = booking.assignedGuardName.ifBlank {
        ReportShareHelper.extractAssignedGuardName(booking.vehicleInfo)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(vertical = 16.dp),
            shape = RoundedCornerShape(22.dp),
            color = Color.White,
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 16.dp)
            ) {
                // 상단 다크 헤더
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0F172A))
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "🧾 발자국동행 투명 정산 영수증",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "카카오내비 추천 경로 기준 · 시내 통행료 0원 (회사 부담)",
                            color = Color(0xFFBAE6FD),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Column(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReceiptMetaRow("오더 번호", booking.id)
                    ReceiptMetaRow("이용 일시", booking.time)
                    ReceiptMetaRow("반려동물", "${booking.petName} (${booking.species})")
                    ReceiptMetaRow("방문 병원", booking.hospitalName)
                    ReceiptMetaRow("담당 가드", guardName)

                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = Color(0xFFE2E8F0))

                    Text(
                        text = "상세 요금 정산 내역",
                        color = Color(0xFF0369A1),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold
                    )

                    lines.forEach { line ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = line.label,
                                fontSize = 12.5.sp,
                                color = if (line.isSubtle) Color(0xFF64748B) else Color(0xFF1E293B),
                                fontWeight = if (line.isSubtle) FontWeight.Normal else FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = line.value,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = line.highlightColorHex?.let { Color(it.toColorInt()) } ?: Color(0xFF0F172A)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // 최종 금액 박스
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFF0F9FF),
                        border = BorderStroke(1.dp, Color(0xFF7DD3FC))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "최종 결제 금액",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0C4A6E)
                            )
                            Text(
                                text = booking.estimatedPrice,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0284C7)
                            )
                        }
                    }

                    // 공식 안내 배지
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFEFCE8),
                        border = BorderStroke(1.dp, Color(0xFFFDE047))
                    ) {
                        Text(
                            text = "🚕 왕복 10km 무료 · 초과 1km당 850원 (100원 반올림) · 부산·양산 시내 유료도로 통행료 전액 회사 부담",
                            fontSize = 11.sp,
                            color = Color(0xFF713F12),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(10.dp),
                            lineHeight = 15.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { TransparentReceiptFormatter.shareReceiptPng(context, booking) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                        ) {
                            Text("📤 이미지 공유", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { TransparentReceiptFormatter.saveReceiptPngToGallery(context, booking) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFF0284C7))
                        ) {
                            Text("💾 갤러리 저장", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                        }
                    }

                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("닫기", color = Color(0xFF64748B), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiptMetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, fontSize = 12.sp, color = Color(0xFF64748B))
        Text(text = value, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
    }
}
