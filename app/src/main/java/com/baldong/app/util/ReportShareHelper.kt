package com.baldong.app.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.graphics.toColorInt
import com.baldong.app.data.model.BookingItem
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.ArrayList
import java.util.Date
import java.util.Locale

/**
 * 📄 발자국동행 진료 리포트 PDF 생성 및 카카오톡/SNS 공유 헬퍼
 */
object ReportShareHelper {

    /**
     * 배차 차량 정보 문자열에서 실제 배정된 담당 가드명을 추출 (미포함 시 기본 문구 반환)
     */
    fun extractAssignedGuardName(vehicleInfo: String, fallback: String = "발자국동행 전담 가드"): String {
        val match = Regex("([가-힣]{2,4}\\s*가드)").find(vehicleInfo)
        return match?.value?.replace(Regex("\\s+"), " ")?.trim() ?: fallback
    }

    /**
     * 0. 갤러리에 이미지 저장 (병원 영수증/처방전 등)
     */
    fun saveBitmapToGallery(context: Context, bitmap: android.graphics.Bitmap, labelSuffix: String = "") {
        try {
            val safeSuffix = labelSuffix.replace(Regex("[^a-zA-Z0-9가-힣_]"), "").take(16)
            val uniqueTag = "${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(4)}"
            val fileName = if (safeSuffix.isNotBlank()) {
                "발자국동행_${safeSuffix}_$uniqueTag.jpg"
            } else {
                "발자국동행_진료자료_$uniqueTag.jpg"
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val contentValues = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                    put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/발자국동행")
                }
                val uri = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { outputStream ->
                        bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 100, outputStream)
                    }
                    Toast.makeText(context, "📸 갤러리('발자국동행' 폴더)에 사진이 저장되었습니다.", Toast.LENGTH_LONG).show()
                }
            } else {
                val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                val appDir = File(picturesDir, "발자국동행")
                if (!appDir.exists()) appDir.mkdirs()
                val file = File(appDir, fileName)
                val outputStream = FileOutputStream(file)
                bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 100, outputStream)
                outputStream.close()
                val mediaScanIntent = Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE)
                mediaScanIntent.data = android.net.Uri.fromFile(file)
                context.sendBroadcast(mediaScanIntent)
                Toast.makeText(context, "📸 갤러리('발자국동행' 폴더)에 사진이 저장되었습니다.", Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            Toast.makeText(context, "사진 저장 실패: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * 0-1. 📸 실시간 바디캠 화면 스냅샷 갤러리 저장
     */
    fun saveBodycamSnapshotToGallery(context: Context, booking: BookingItem, rawBmp: android.graphics.Bitmap?) {
        val width = 1080
        val height = 720
        val bmp = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
        try {
            val canvas = android.graphics.Canvas(bmp)

            if (rawBmp != null) {
                val srcRect = android.graphics.Rect(0, 0, rawBmp.width, rawBmp.height)
                val dstRect = android.graphics.Rect(0, 0, width, height)
                canvas.drawBitmap(rawBmp, srcRect, dstRect, null)
            } else {
                canvas.drawColor(android.graphics.Color.parseColor("#0F172A"))
            }

            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

            // 상단 오버레이 바
            paint.color = android.graphics.Color.parseColor("#CC000000")
            canvas.drawRect(0f, 0f, width.toFloat(), 80f, paint)

            // REC 빨간 점 및 시각 타임스탬프
            paint.color = android.graphics.Color.parseColor("#EF4444")
            canvas.drawCircle(40f, 40f, 12f, paint)

            paint.color = android.graphics.Color.WHITE
            paint.textSize = 28f
            paint.isFakeBoldText = true
            val timeStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.KOREAN).format(Date())
            canvas.drawText("● REC  $timeStr", 65f, 49f, paint)

            // 하단 오버레이 바
            paint.color = android.graphics.Color.parseColor("#E60F172A")
            canvas.drawRect(0f, height - 110f, width.toFloat(), height.toFloat(), paint)

            paint.color = android.graphics.Color.parseColor("#38BDF8")
            paint.textSize = 30f
            paint.isFakeBoldText = true
            canvas.drawText("🐾 [발자국동행] '${booking.petName}' 아이 안심 바디캠 캡처", 35f, height - 60f, paint)

            paint.color = android.graphics.Color.LTGRAY
            paint.textSize = 22f
            paint.isFakeBoldText = false
            canvas.drawText("🚙 케어카 | 🏡 ${booking.pickupAddress.ifBlank { "자택" }} ➔ 🏥 ${booking.hospitalName}", 35f, height - 22f, paint)

            saveBitmapToGallery(context, bmp)
        } catch (e: Exception) {
            Toast.makeText(context, "캡처 저장 실패: ${e.message}", Toast.LENGTH_SHORT).show()
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    /**
     * 0-2. 🖼️ 이미지 URI 문자열을 갤러리에 저장
     */
    fun saveUriToGallery(context: Context, imageUriStr: String?, title: String = "안심사진") {
        if (imageUriStr.isNullOrBlank()) {
            Toast.makeText(context, "저장할 사진 정보가 없습니다.", Toast.LENGTH_SHORT).show()
            return
        }
        if (imageUriStr.startsWith("http://") || imageUriStr.startsWith("https://")) {
            Thread {
                val bmp = downloadBitmapFromUrl(imageUriStr)
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    if (bmp != null) {
                        saveBitmapToGallery(context, bmp, title)
                    } else {
                        Toast.makeText(context, "클라우드 사진 다운로드 실패", Toast.LENGTH_SHORT).show()
                    }
                }
            }.start()
            return
        }
        val bmp = com.baldong.app.data.firebase.FirebaseSyncManager.decodeImageFromUriOrDataUrl(context, imageUriStr)
        if (bmp != null) {
            saveBitmapToGallery(context, bmp, title)
        } else {
            Toast.makeText(context, "사진 불러오기 실패", Toast.LENGTH_SHORT).show()
        }
    }

    private fun downloadBitmapFromUrl(urlStr: String): android.graphics.Bitmap? {
        val trimmed = urlStr.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true) && !trimmed.startsWith("http://", ignoreCase = true)) {
            return null
        }
        var conn: java.net.HttpURLConnection? = null
        return try {
            conn = (java.net.URL(trimmed).openConnection() as? java.net.HttpURLConnection)?.apply {
                connectTimeout = 8000
                readTimeout = 10000
                doInput = true
                instanceFollowRedirects = true
            } ?: return null
            if (conn.responseCode !in 200..299) return null
            val bytes = conn.inputStream.use { stream ->
                val baos = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                val maxBytes = 10 * 1024 * 1024 // 10MB OOM 상한 보호
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) return null
                    baos.write(buf, 0, read)
                }
                baos.toByteArray()
            }
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > 1280 || bounds.outHeight / sample > 1280) {
                sample *= 2
            }
            val decodeOpts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
        } catch (_: Throwable) {
            null
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }

    /**
     * 👨‍👩‍👧‍👦 앱 미설치 가족/지인용 실시간 이동 추적 웹링크 공유 (개인정보 미노출)
     */
    fun shareFamilyLiveTrackingLink(context: Context, booking: BookingItem) {
        try {
            com.baldong.app.data.firebase.FirebaseSyncManager.syncPublicTrackingSnapshot(
                booking = booking,
                preserveExistingOwner = true
            )
            val trackingUrl = com.baldong.app.data.firebase.FirebaseSyncManager.getFamilyTrackingUrl(booking)
            val guardLabel = booking.assignedGuardName.ifBlank { extractAssignedGuardName(booking.vehicleInfo) }
            val shareText = """
                🐾 [발자국동행] '${booking.petName}' 실시간 안심 이동 추적 링크
                
                앱을 설치하지 않아도 아래 링크를 누르면 우리 아이의 병원 이동·진료 진행 현황과 차량 위치를 실시간으로 보실 수 있습니다!
                
                🏥 방문 병원: ${booking.hospitalName}
                👨‍✈️ 담당 가드: $guardLabel
                📍 현재 상태: ${booking.status}
                
                🔗 실시간 추적 보기:
                $trackingUrl
            """.trimIndent()

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "[발자국동행] ${booking.petName} 실시간 위치 보기")
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            context.startActivity(Intent.createChooser(intent, "👨‍👩‍👧‍👦 가족에게 실시간 위치 링크 공유"))
        } catch (e: Exception) {
            Toast.makeText(context, "위치 링크 공유 실패: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * 1. 카카오톡 / 메시지 텍스트 진료 리포트 공유하기
     */
    fun shareReportViaKakaoOrSms(context: Context, booking: BookingItem) {
        try {
            val shareText = """
                🐾 [발자국동행] ${booking.petName} 아이 제휴병원 진료 결과 리포트
                ────────────────────
                • 환자 정보: ${booking.petName} (${booking.species})
                • 보호자: ${booking.ownerName} 님
                • 진료 병원: ${booking.hospitalName}
                • 진료 일시: ${booking.time}
                • 이송 차량: ${booking.vehicleInfo}
                
                📋 담당 수의사 종합 소견:
                ${booking.doctorNote.ifEmpty { "진료 결과 이상 소견 없이 건강한 상태입니다." }}
                
                💊 처방 및 케어 지침:
                ${booking.prescription.ifEmpty { "별도 처방약 없음 (정상 귀가)" }}
                
                ※ 앱 내에서 병원 영수증, 수의사 진료 기록지, 처방전 등 상세 사진 자료를 확인할 수 있습니다.
                
                ────────────────────
                발자국동행 1:1 안심 케어 서비스로 안전하게 귀가 완료되었습니다.
            """.trimIndent()

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, shareText)
                putExtra(Intent.EXTRA_SUBJECT, "[발자국동행] ${booking.petName} 진료 리포트")
            }
            context.startActivity(Intent.createChooser(intent, "진료 리포트 가족/카카오톡 공유"))
        } catch (e: Exception) {
            Toast.makeText(context, "공유하기를 실행할 수 없습니다: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * 1.5. 펫보험 원터치 청구서 카카오톡/문자 공유 헬퍼
     */
    fun shareInsuranceClaimReport(context: Context, booking: BookingItem) {
        try {
            val shareText = buildInsuranceSummaryText(booking)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, shareText)
                putExtra(Intent.EXTRA_SUBJECT, "[펫보험 청구] ${booking.petName} 진료 서류")
            }
            context.startActivity(Intent.createChooser(intent, "펫보험 간편 청구서 공유하기"))
        } catch (e: Exception) {
            Toast.makeText(context, "공유하기 실패: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun buildInsuranceSummaryText(booking: BookingItem): String {
        val receiptCount = (listOfNotNull(booking.receiptImageUri) + booking.extraReceiptImageUris)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .size
        val prescriptionCount = (listOfNotNull(booking.prescriptionImageUri) + booking.extraPrescriptionImageUris)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .size
        val receiptStatus = when {
            receiptCount > 1 -> "첨부 완료 (${receiptCount}장) ✅"
            receiptCount == 1 -> "첨부 완료 ✅"
            else -> "미등록"
        }
        val prescriptionStatus = when {
            prescriptionCount > 1 -> "첨부 완료 (${prescriptionCount}장) ✅"
            prescriptionCount == 1 -> "첨부 완료 ✅"
            else -> "미등록"
        }
        return """
            🏥 [발자국동행] 펫보험 간편 보험금 청구 서류 묶음
            ────────────────────
            • 피보험자(보호자): ${booking.ownerName}
            • 피보험 객체(반려동물): ${booking.petName} (${booking.species})
            • 진료 일시: ${booking.time}
            • 방문 동물병원: ${booking.hospitalName}
            
            🩺 수의사 진단 및 소견:
            ${booking.doctorNote.ifEmpty { "슬개골/내과/피부 등 정밀 검진 및 처방 수속" }}
            
            💊 처방 및 투약 지침:
            ${booking.prescription.ifEmpty { "병원 처방약 및 주사 처치 완료" }}
            
            🧾 첨부 파일 구성:
            - 진료 리포트 공식 PDF: 포함 ✅
            - 병원 진료비 영수증 사진: $receiptStatus
            - 수의사 소견서/진료차트 사진: ${if (!booking.clinicalNoteImageUri.isNullOrBlank()) "첨부 완료 ✅" else "미등록"}
            - 처방전 및 약 봉투 사진: $prescriptionStatus
            
            ────────────────────
            ※ 메리츠화재, DB손해보험, KB손해보험, 현대해상 등 펫보험 앱/카카오톡 청구 서류로 즉시 제출 가능합니다.
        """.trimIndent()
    }

    private fun collectInsuranceImageEntries(booking: BookingItem): List<Pair<String, String>> {
        val receipts = (listOfNotNull(booking.receiptImageUri) + booking.extraReceiptImageUris)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        val prescriptions = (listOfNotNull(booking.prescriptionImageUri) + booking.extraPrescriptionImageUris)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        val entries = mutableListOf<Pair<String, String>>()
        receipts.forEachIndexed { idx, uri ->
            val label = if (receipts.size > 1) "영수증_${idx + 1}" else "영수증"
            entries.add(label to uri)
        }
        booking.clinicalNoteImageUri?.trim()?.takeIf { it.isNotBlank() }?.let { uri ->
            entries.add("소견서" to uri)
        }
        prescriptions.forEachIndexed { idx, uri ->
            val label = if (prescriptions.size > 1) "처방전_${idx + 1}" else "처방전"
            entries.add(label to uri)
        }
        return entries
    }

    /**
     * 🧾 5번 기능: 펫보험 청구 서류 원클릭 묶음 공유 (PDF 리포트 + 영수증·추가영수증 + 소견서 + 처방전·추가처방전 일괄 첨부)
     */
    fun sharePetInsuranceBundle(context: Context, booking: BookingItem) {
        Toast.makeText(context, "🧾 펫보험 청구 서류 묶음(PDF + 영수증·처방전)을 준비 중입니다...", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val reportsDir = File(context.cacheDir, "reports").apply {
                    if (!exists()) mkdirs()
                }
                val ts = System.currentTimeMillis()
                // 24시간 이상 지난 임시 공유 캐시 파일 자동 정리 (용량 누적 방지)
                reportsDir.listFiles()?.forEach { oldFile ->
                    if (oldFile.isFile && (ts - oldFile.lastModified() > 24L * 60L * 60L * 1000L)) {
                        try { oldFile.delete() } catch (_: Exception) {}
                    }
                }
                val safePet = booking.petName.replace(Regex("[^a-zA-Z0-9가-힣_]"), "").ifBlank { "pet" }
                val uris = ArrayList<Uri>()
                val authority = "${context.packageName}.fileprovider"

                // 1) 정식 PDF 진료 리포트 생성
                val pdfFile = File(reportsDir, "발자국동행_펫보험리포트_${safePet}_$ts.pdf")
                if (writePdfReportToFile(booking, pdfFile)) {
                    uris.add(FileProvider.getUriForFile(context, authority, pdfFile))
                }

                // 2) 영수증(다중) · 소견서 · 처방전(다중) 이미지 파일 변환 첨부
                val imageEntries = collectInsuranceImageEntries(booking)
                imageEntries.forEachIndexed { idx, (label, uriStr) ->
                    val bmp = if (uriStr.startsWith("http://") || uriStr.startsWith("https://")) {
                        downloadBitmapFromUrl(uriStr)
                    } else {
                        com.baldong.app.data.firebase.FirebaseSyncManager.decodeImageFromUriOrDataUrl(context, uriStr)
                    }
                    if (bmp != null) {
                        val imgFile = File(reportsDir, "발자국동행_${label}_${safePet}_${ts}_$idx.jpg")
                        FileOutputStream(imgFile).use { fos ->
                            bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, fos)
                        }
                        uris.add(FileProvider.getUriForFile(context, authority, imgFile))
                    }
                }

                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    if (uris.isEmpty()) {
                        shareInsuranceClaimReport(context, booking)
                        return@post
                    }
                    val shareIntent = if (uris.size == 1) {
                        Intent(Intent.ACTION_SEND).apply {
                            type = "application/pdf"
                            putExtra(Intent.EXTRA_STREAM, uris[0])
                            putExtra(Intent.EXTRA_SUBJECT, "[펫보험 청구 묶음] ${booking.petName} 진료 서류")
                            putExtra(Intent.EXTRA_TEXT, buildInsuranceSummaryText(booking))
                            clipData = ClipData.newRawUri("펫보험 청구 서류", uris[0])
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                    } else {
                        Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                            type = "*/*"
                            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                            putExtra(Intent.EXTRA_SUBJECT, "[펫보험 청구 묶음] ${booking.petName} 진료 서류 (${uris.size}건)")
                            putExtra(Intent.EXTRA_TEXT, buildInsuranceSummaryText(booking))
                            val clip = ClipData.newRawUri("펫보험 청구 서류 묶음", uris[0])
                            for (i in 1 until uris.size) {
                                clip.addItem(ClipData.Item(uris[i]))
                            }
                            clipData = clip
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                    }
                    try {
                        val chooser = Intent.createChooser(shareIntent, "🧾 펫보험 청구 서류 묶음 공유 (${uris.size}개 파일)")
                        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        context.startActivity(chooser)
                    } catch (e: Exception) {
                        Toast.makeText(context, "공유할 앱을 찾을 수 없습니다: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    Toast.makeText(context, "서류 묶음 공유 중 오류: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    /**
     * 💾 5번 기능 보조: 펫보험 서류 전체 일괄 기기 저장 (다운로드 폴더 PDF + 갤러리 영수증·추가영수증/소견서/처방전·추가처방전)
     */
    fun saveAllInsuranceDocsToDevice(context: Context, booking: BookingItem) {
        generateAndSavePdfReport(context, booking)
        val imgs = collectInsuranceImageEntries(booking)
        imgs.forEach { (label, uriStr) ->
            saveUriToGallery(context, uriStr, label)
        }
        val countMsg = if (imgs.isEmpty()) "진료 리포트 PDF 1건 저장 완료" else "PDF 1건 + 첨부 사진 ${imgs.size}장 일괄 저장 완료"
        Toast.makeText(context, "💾 $countMsg", Toast.LENGTH_LONG).show()
    }

    /**
     * 1.8. 📸 인스타그램 / 카카오 스토리 / SNS 자랑하기 공유 헬퍼 (4번 업데이트)
     */
    fun shareReportToInstagramOrSns(context: Context, booking: BookingItem) {
        try {
            val guardLabel = extractAssignedGuardName(booking.vehicleInfo)
            val snsShareText = """
                🐶🐾 [발자국동행] 오늘 ${booking.petName}의 병원 안심 케어 완수! ❤️
                
                🏥 방문 병원: ${booking.hospitalName}
                🚘 이동 차량: ${booking.vehicleInfo}
                👨‍✈️ 담당 가드: ${guardLabel}님
                
                🩺 진료 소견: ${booking.doctorNote.ifEmpty { "이상 없이 씩씩하고 건강하게 잘 마쳤어요! 🐶✨" }}
                
                #발자국동행 #반려동물동행 #펫택시 #${booking.petName} #안심케어카 #양산동물병원 #부산동물병원
            """.trimIndent()

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, snsShareText)
            }
            context.startActivity(Intent.createChooser(intent, "📸 인스타그램 / SNS 자랑하기 공유"))
        } catch (e: Exception) {
            Toast.makeText(context, "SNS 공유를 실행할 수 없습니다: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * 1.9. 🗺️ 동물병원 T맵 / 카카오내비 / 네이버지도 바로 길안내 연동
     */
    fun launchHospitalNavigation(context: Context, hospitalName: String, address: String) {
        launchNavigationApp(context, hospitalName, address, "tmap")
    }

    private fun buildPdfDocument(booking: BookingItem): PdfDocument {
        val pdfDoc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // A4 사이즈 (595 x 842 pt)
        val page = pdfDoc.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        val titlePaint = Paint().apply {
            color = "#0284C7".toColorInt()
            textSize = 20f
            isFakeBoldText = true
        }
        val subPaint = Paint().apply {
            color = "#334155".toColorInt()
            textSize = 12f
        }
        val boldPaint = Paint().apply {
            color = "#0F172A".toColorInt()
            textSize = 13f
            isFakeBoldText = true
        }
        val linePaint = Paint().apply {
            color = "#CBD5E1".toColorInt()
            strokeWidth = 1.5f
        }

        // 상단 헤더
        canvas.drawText("🐾 발자국동행 수의사 정식 진료 리포트", 40f, 60f, titlePaint)
        canvas.drawText("발행처: (주)위드파우 | 발자국동행 반려동물 안심병원 동행센터", 40f, 85f, subPaint)
        val nowStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREAN).format(Date())
        canvas.drawText("발행일시: $nowStr", 380f, 85f, subPaint)
        canvas.drawLine(40f, 100f, 555f, 100f, linePaint)

        // 기본 정보 박스
        var y = 130f
        canvas.drawText("1. 기본 진료 및 이송 개요", 40f, y, boldPaint); y += 24f
        canvas.drawText("• 환자명: ${booking.petName} (${booking.species})", 50f, y, subPaint); y += 20f
        canvas.drawText("• 보호자 성함: ${booking.ownerName}", 50f, y, subPaint); y += 20f
        canvas.drawText("• 진료 동물병원: ${booking.hospitalName}", 50f, y, subPaint); y += 20f
        canvas.drawText("• 안심 이송 차량: ${booking.vehicleInfo}", 50f, y, subPaint); y += 20f
        val assignedGuardName = booking.assignedGuardName.ifBlank { extractAssignedGuardName(booking.vehicleInfo) }
        canvas.drawText("• 담당 가드: $assignedGuardName (1:1 안심 모니터링 수행)", 50f, y, subPaint); y += 30f

        canvas.drawLine(40f, y, 555f, y, linePaint); y += 25f

        // 2. 수의사 소견
        canvas.drawText("2. 담당 수의사 종합 소견", 40f, y, boldPaint); y += 24f
        val note = booking.doctorNote.ifEmpty { "진료 결과 특이 이상 소견 없이 건강한 상태이며 기본 활력 징후 양호합니다." }
        val words = note.chunked(38)
        for (w in words) {
            if (y > 760f) break
            canvas.drawText(w, 50f, y, subPaint)
            y += 20f
        }
        y += 15f

        canvas.drawLine(40f, y, 555f, y, linePaint); y += 25f

        // 3. 처방 및 홈케어 지침
        canvas.drawText("3. 처방 및 홈케어 안내", 40f, y, boldPaint); y += 24f
        val prescription = booking.prescription.ifEmpty { "별도 내복약 처방 없음. 스트레스 완화 및 충분한 수분 섭취 권장." }
        val pWords = prescription.chunked(38)
        for (w in pWords) {
            if (y > 760f) break
            canvas.drawText(w, 50f, y, subPaint)
            y += 20f
        }
        y += 30f

        canvas.drawLine(40f, y, 555f, y, linePaint); y += 30f

        // 4. 첨부 파일 안내
        val attachedPhotoCount = collectInsuranceImageEntries(booking).size
        if (attachedPhotoCount > 0 && y < 740f) {
            canvas.drawText("4. 영수증 및 진료 자료 첨부 (총 ${attachedPhotoCount}장)", 40f, y, boldPaint); y += 24f
            canvas.drawText("앱 내 진료 리포트 및 펫보험 서류 묶음에서 영수증·소견서·처방전 사진을 확인 가능합니다.", 50f, y, subPaint); y += 20f
            canvas.drawLine(40f, y, 555f, y, linePaint); y += 30f
        }

        // 5. 하단 직인 및 보증
        if (y < 790f) {
            canvas.drawText("상기 진료 동행 및 안심 케어 과정이 이상 없이 완료되었음을 공식 확인합니다.", 40f, y, subPaint); y += 30f
            canvas.drawText("발자국동행 동물병원 동행 케어 총괄", 260f, y, boldPaint)
            val sealPaint = Paint().apply {
                color = "#DC2626".toColorInt()
                textSize = 14f
                isFakeBoldText = true
            }
            canvas.drawText(" [동행인증 ㊞]", 450f, y, sealPaint)
        }

        pdfDoc.finishPage(page)
        return pdfDoc
    }

    private fun writePdfReportToFile(booking: BookingItem, outputFile: File): Boolean {
        val pdfDoc = buildPdfDocument(booking)
        return try {
            FileOutputStream(outputFile).use { fos ->
                pdfDoc.writeTo(fos)
            }
            true
        } catch (_: Exception) {
            false
        } finally {
            pdfDoc.close()
        }
    }

    /**
     * 2. 정식 PDF 진료 리포트 문서 생성 및 저장
     */
    fun generateAndSavePdfReport(context: Context, booking: BookingItem): File? {
        return try {
            val pdfDoc = buildPdfDocument(booking)
            val fileName = "발자국동행_진료리포트_${booking.petName}_${System.currentTimeMillis()}.pdf"

            // 스마트폰 '다운로드' 폴더에 저장 (MediaStore 활용)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val contentValues = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                    put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/발자국동행")
                }

                val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { outputStream ->
                        pdfDoc.writeTo(outputStream)
                    }
                    pdfDoc.close()
                    Toast.makeText(context, "📄 내 파일 > 다운로드 > '발자국동행' 폴더에 PDF가 저장되었습니다.", Toast.LENGTH_LONG).show()
                    return null
                }
            } else {
                // 안드로이드 9 이하 레거시 저장
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val appDir = File(downloadsDir, "발자국동행")
                if (!appDir.exists()) appDir.mkdirs()

                val file = File(appDir, fileName)
                FileOutputStream(file).use { outputStream ->
                    pdfDoc.writeTo(outputStream)
                }
                pdfDoc.close()

                Toast.makeText(context, "📄 다운로드 폴더에 PDF가 저장되었습니다.", Toast.LENGTH_LONG).show()
                return file
            }

            pdfDoc.close()
            null
        } catch (e: Exception) {
            Toast.makeText(context, "PDF 저장 실패 (저장소 권한 등을 확인하세요): ${e.message}", Toast.LENGTH_SHORT).show()
            null
        }
    }

    /**
     * 🚘 T맵 / 카카오내비 / 네이버지도 원클릭 출동 내비게이션 연동
     */
    fun launchNavigationApp(context: Context, destName: String, address: String, naviType: String = "tmap") {
        try {
            val encodedName = java.net.URLEncoder.encode(destName, "UTF-8")
            val encodedAddr = java.net.URLEncoder.encode(address, "UTF-8")

            when (naviType.lowercase()) {
                "tmap" -> {
                    val tmapUri = android.net.Uri.parse("tmap://search?name=$encodedName")
                    val intent = Intent(Intent.ACTION_VIEW, tmapUri)
                    try {
                        context.startActivity(intent)
                    } catch (_: android.content.ActivityNotFoundException) {
                        val webUri = android.net.Uri.parse("https://map.naver.com/v5/search/$encodedAddr")
                        context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
                        Toast.makeText(context, "🧭 T맵 미설치로 웹지도로 연결합니다.", Toast.LENGTH_SHORT).show()
                    }
                }
                "kakaonavi" -> {
                    val kakaoUri = android.net.Uri.parse("kakaonavi://search?q=$encodedName")
                    val intent = Intent(Intent.ACTION_VIEW, kakaoUri)
                    try {
                        context.startActivity(intent)
                    } catch (_: android.content.ActivityNotFoundException) {
                        val webUri = android.net.Uri.parse("https://map.kakao.com/link/search/$encodedAddr")
                        context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
                        Toast.makeText(context, "🟡 카카오내비 미설치로 웹지도로 연결합니다.", Toast.LENGTH_SHORT).show()
                    }
                }
                else -> {
                    val naverUri = android.net.Uri.parse("nmap://search?query=$encodedName")
                    val intent = Intent(Intent.ACTION_VIEW, naverUri)
                    try {
                        context.startActivity(intent)
                    } catch (_: android.content.ActivityNotFoundException) {
                        val webUri = android.net.Uri.parse("https://map.naver.com/v5/search/$encodedAddr")
                        context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
                        Toast.makeText(context, "🗺️ 네이버지도 미설치로 웹지도로 연결합니다.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        } catch (e: Exception) {
            Toast.makeText(context, "내비게이션 실행: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
