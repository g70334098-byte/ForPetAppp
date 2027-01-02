@file:Suppress("DEPRECATION", "ApplySharedPref")
package com.baldong.app.data.firebase

import android.content.Context
import android.util.Log
import com.baldong.app.data.model.BookingItem
import com.baldong.app.service.BaldongFirebaseMessagingService
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.launch

/**
 * ☁️ 발자국동행 실시간 Cloud Firestore 통합 동기화 매니저
 * - 보호자 스마트폰 ↔ 담당 가드 앱 ↔ PC 웹 관리자 포털 간 100% 실시간 3자 동기화
 * - 오더 생성/수정, 6단계 동선 상태, 가드 차량 실시간 GPS 위치 스트리밍 처리
 */
object FirebaseSyncManager {

    private const val TAG = "BaldongFirebaseSync"
    private const val USERS_COLLECTION = "users"
    private const val ORDERS_COLLECTION = "orders"
    private const val GUARD_LIVE_COLLECTION = "guard_live"
    private const val CAR_DOC_ID = "ray_care_car"
    private const val PREF_OFFLINE_SYNC = "ForPetOfflineSyncPrefs"
    private const val KEY_PENDING_ORDERS = "pending_orders_queue"
    private const val KEY_PENDING_STATUSES = "pending_statuses_queue"

    private val firestore: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance()
    }

    // 무료 Spark 요금제(Firebase Storage 미활성화) 환경에서 반복 대기 없이 즉시 경량 Base64 폴백 처리
    @Volatile
    private var cloudStorageUnavailable: Boolean = false

    /**
     * 🔄 EXIF Orientation(1~8 전체)에 따라 비트맵을 정방향으로 회전/반전 보정
     */
    fun applyExifOrientation(
        bitmap: android.graphics.Bitmap,
        orientation: Int
    ): android.graphics.Bitmap {
        val matrix = android.graphics.Matrix()
        when (orientation) {
            android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.setRotate(180f)
                matrix.postScale(-1f, 1f)
            }
            android.media.ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            android.media.ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
            else -> return bitmap
        }
        return try {
            val rotated = android.graphics.Bitmap.createBitmap(
                bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true
            )
            if (rotated !== bitmap) bitmap.recycle()
            rotated
        } catch (_: Throwable) {
            bitmap
        }
    }

    fun readExifOrientationFromBytes(bytes: ByteArray): Int {
        return try {
            java.io.ByteArrayInputStream(bytes).use { stream ->
                android.media.ExifInterface(stream).getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION,
                    android.media.ExifInterface.ORIENTATION_NORMAL
                )
            }
        } catch (_: Throwable) {
            android.media.ExifInterface.ORIENTATION_NORMAL
        }
    }

    /**
     * 📸 초고화소(12MP~50MP) OOM 방지 다운샘플링 + EXIF/HEIC 세로/가로 정방향 회전 완벽 보정 공용 디코더
     */
    fun decodeSafeOrientedBitmap(
        context: Context,
        uri: android.net.Uri,
        maxDim: Int = 1280,
        useRgb565: Boolean = false
    ): android.graphics.Bitmap? {
        // 1차 (Android 9+ API 28+): ImageDecoder가 JPEG/HEIC/HEIF/WebP EXIF 회전을 네이티브로 100% 정방향 보정
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            val decodedByImageDecoder = try {
                val source = if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                    android.graphics.ImageDecoder.createSource(java.io.File(uri.path!!))
                } else {
                    android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
                }
                android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                    val srcW = info.size.width
                    val srcH = info.size.height
                    if (srcW > 0 && srcH > 0) {
                        val ratio = minOf(maxDim.toFloat() / srcW, maxDim.toFloat() / srcH, 1.0f)
                        val targetW = (srcW * ratio).toInt().coerceAtLeast(1)
                        val targetH = (srcH * ratio).toInt().coerceAtLeast(1)
                        if (targetW < srcW || targetH < srcH) {
                            decoder.setTargetSize(targetW, targetH)
                        }
                    }
                }
            } catch (_: Throwable) {
                null
            }
            if (decodedByImageDecoder != null) {
                return decodedByImageDecoder
            }
        }

        // 2차 폴백 (API 24~27 또는 ImageDecoder 실패 시): FileDescriptor 우선 EXIF 판독 + BitmapFactory
        return try {
            val boundsOpts = android.graphics.BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            context.contentResolver.openInputStream(uri)?.use { input ->
                android.graphics.BitmapFactory.decodeStream(input, null, boundsOpts)
            }
            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) return null

            var sampleSize = 1
            while ((srcW / sampleSize) > maxDim * 2 && (srcH / sampleSize) > maxDim * 2) {
                sampleSize *= 2
            }

            val orientation = try {
                if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                    android.media.ExifInterface(uri.path!!).getAttributeInt(
                        android.media.ExifInterface.TAG_ORIENTATION,
                        android.media.ExifInterface.ORIENTATION_NORMAL
                    )
                } else {
                    var found = android.media.ExifInterface.ORIENTATION_UNDEFINED
                    try {
                        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                            found = android.media.ExifInterface(pfd.fileDescriptor).getAttributeInt(
                                android.media.ExifInterface.TAG_ORIENTATION,
                                android.media.ExifInterface.ORIENTATION_NORMAL
                            )
                        }
                    } catch (_: Throwable) {}
                    if (found == android.media.ExifInterface.ORIENTATION_UNDEFINED) {
                        context.contentResolver.openInputStream(uri)?.use { exifStream ->
                            found = android.media.ExifInterface(exifStream).getAttributeInt(
                                android.media.ExifInterface.TAG_ORIENTATION,
                                android.media.ExifInterface.ORIENTATION_NORMAL
                            )
                        }
                    }
                    found
                }
            } catch (_: Throwable) {
                android.media.ExifInterface.ORIENTATION_NORMAL
            }

            val decodeOpts = android.graphics.BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                if (useRgb565) {
                    inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
                }
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { input ->
                android.graphics.BitmapFactory.decodeStream(input, null, decodeOpts)
            } ?: return null

            val oriented = applyExifOrientation(decoded, orientation)

            val ratio = minOf(maxDim.toFloat() / oriented.width, maxDim.toFloat() / oriented.height, 1.0f)
            val targetW = (oriented.width * ratio).toInt().coerceAtLeast(1)
            val targetH = (oriented.height * ratio).toInt().coerceAtLeast(1)
            if (targetW != oriented.width || targetH != oriented.height) {
                val resized = android.graphics.Bitmap.createScaledBitmap(oriented, targetW, targetH, true)
                if (resized !== oriented) oriented.recycle()
                resized
            } else {
                oriented
            }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * 📸 스마트폰 로컬 URI 이미지를 정방향 회전 보정 + 압축된 Base64 Data URI로 변환 (가드 ↔ 보호자 ↔ PC 홈페이지 ↔ iOS 간 100% 사진 공유)
     */
    fun encodeImageUriToDataUrl(context: Context, uriStr: String?): String? {
        if (uriStr.isNullOrBlank()) return null
        if (uriStr.startsWith("data:image") || uriStr.startsWith("http://") || uriStr.startsWith("https://")) return uriStr
        return try {
            val uri = android.net.Uri.parse(uriStr)
            val scaled = decodeSafeOrientedBitmap(context, uri, maxDim = 512, useRgb565 = false) ?: return null

            // 적응형 JPEG 압축 (장당 ~50KB 이하 유지 -> 다중 사진 Firestore 1MB 한도 안전 보장)
            val baos = java.io.ByteArrayOutputStream()
            val maxRawBytes = 50_000
            var quality = 74
            var jpegBytes: ByteArray
            while (true) {
                baos.reset()
                scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, baos)
                jpegBytes = baos.toByteArray()
                if (jpegBytes.size <= maxRawBytes || quality <= 34) break
                quality -= 10
            }
            if (!scaled.isRecycled) scaled.recycle()

            val base64 = android.util.Base64.encodeToString(jpegBytes, android.util.Base64.NO_WRAP)
            "data:image/jpeg;base64,$base64"
        } catch (_: Throwable) {
            null
        }
    }

    fun decodeImageFromUriOrDataUrl(context: Context, uriOrData: String?): android.graphics.Bitmap? {
        if (uriOrData.isNullOrBlank()) return null
        return try {
            if (uriOrData.startsWith("data:image")) {
                val base64Part = uriOrData.substringAfter("base64,", "")
                if (base64Part.isNotEmpty() && base64Part.length <= 2_500_000) {
                    val bytes = android.util.Base64.decode(base64Part, android.util.Base64.DEFAULT)
                    val orientation = readExifOrientationFromBytes(bytes)
                    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    var sample = 1
                    while (bounds.outWidth / sample > 1280 || bounds.outHeight / sample > 1280) {
                        sample *= 2
                    }
                    val options = android.graphics.BitmapFactory.Options().apply {
                        inSampleSize = sample
                    }
                    val decoded = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                        ?: return null
                    applyExifOrientation(decoded, orientation)
                } else null
            } else {
                val uri = android.net.Uri.parse(uriOrData)
                decodeSafeOrientedBitmap(context, uri, maxDim = 1280)
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun isNetworkConnected(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return true
            val activeNet = cm.activeNetworkInfo
            activeNet != null && activeNet.isConnectedOrConnecting
        } catch (_: Exception) {
            true
        }
    }

    fun getPendingSyncCount(context: Context): Int {
        return try {
            val prefs = context.getSharedPreferences(PREF_OFFLINE_SYNC, Context.MODE_PRIVATE)
            val orders = org.json.JSONArray(prefs.getString(KEY_PENDING_ORDERS, "[]") ?: "[]")
            val statuses = org.json.JSONArray(prefs.getString(KEY_PENDING_STATUSES, "[]") ?: "[]")
            orders.length() + statuses.length()
        } catch (_: Exception) {
            0
        }
    }

    private fun enqueuePendingOrder(context: Context, booking: BookingItem) {
        try {
            val prefs = context.getSharedPreferences(PREF_OFFLINE_SYNC, Context.MODE_PRIVATE)
            val existingJson = prefs.getString(KEY_PENDING_ORDERS, "[]") ?: "[]"
            val array = org.json.JSONArray(existingJson)
            val obj = org.json.JSONObject().apply {
                put("id", booking.id)
                put("userId", booking.userId)
                put("userEmail", booking.userEmail)
                put("serviceTrim", booking.serviceTrim)
                put("serviceType", booking.serviceType)
                put("species", booking.species)
                put("petName", booking.petName)
                put("ownerName", booking.ownerName)
                put("ownerPhone", booking.ownerPhone)
                put("pickupAddress", booking.pickupAddress)
                put("hospitalName", booking.hospitalName)
                put("time", booking.time)
                put("status", booking.status)
                put("vehicleInfo", booking.vehicleInfo)
                put("symptomNote", booking.symptomNote)
                put("estimatedPrice", booking.estimatedPrice)
                put("waitingPackageHours", booking.waitingPackageHours)
                put("isCompleted", booking.isCompleted)
                put("doctorNote", booking.doctorNote)
                put("prescription", booking.prescription)
                put("receiptImageUri", booking.receiptImageUri ?: "")
                put("clinicalNoteImageUri", booking.clinicalNoteImageUri ?: "")
                put("prescriptionImageUri", booking.prescriptionImageUri ?: "")
                put("bodycamPhotoUri", booking.bodycamPhotoUri ?: "")
                put("bodycamLiveUrl", booking.bodycamLiveUrl ?: "")
                put("returnPhotoUri", booking.returnPhotoUri ?: "")
                put("guardRating", booking.guardRating)
                put("guardReview", booking.guardReview)
                put("protectorGuardRating", booking.protectorGuardRating)
                put("protectorGuardReview", booking.protectorGuardReview)
                put("petCareNote", booking.petCareNote)
                put("doorlockPhotoUri", booking.doorlockPhotoUri ?: "")
                put("encryptedDoorlock", booking.encryptedDoorlock ?: "")
                put("doorlockPurged", booking.doorlockPurged)
                put("usedPoints", booking.usedPoints)
                put("couponId", booking.couponId ?: "")
                put("multiPetDiscountAmount", booking.multiPetDiscountAmount)
                put("selectedPetList", booking.selectedPetList ?: "")
                put("familyPhone", booking.familyPhone)
                put("petTags", booking.petTags)
                put("vetQuestions", booking.vetQuestions)
                put("vetAnswers", booking.vetAnswers)
                put("dispatchStatus", booking.dispatchStatus)
                put("assignedGuardName", booking.assignedGuardName)
                put("dispatchRejectReason", booking.dispatchRejectReason)
                put("trackingToken", booking.trackingToken)
                put("estimatedRoundTripKm", booking.estimatedRoundTripKm)
                put("distanceSurcharge", booking.distanceSurcharge)
                put("proxyConsentAgreed", booking.proxyConsentAgreed)
                put("vetFeeApprovalLimit", booking.vetFeeApprovalLimit)
                put("proxySignatureDataUrl", booking.proxySignatureDataUrl)
                put("proxySignedAt", booking.proxySignedAt)
                put("pickupSafetyChecklist", booking.pickupSafetyChecklist)
                put("pickupSafetyNote", booking.pickupSafetyNote)
                put("pickupSafetyCheckedAt", booking.pickupSafetyCheckedAt)
                put("doorlockLiabilityAgreed", booking.doorlockLiabilityAgreed)
                put("doorlockSignatureDataUrl", booking.doorlockSignatureDataUrl)
                put("doorlockSignedAt", booking.doorlockSignedAt)
                put("extraFeeAmount", booking.extraFeeAmount)
                put("extraFeeReason", booking.extraFeeReason)
                put("extraFeePaid", booking.extraFeePaid)
                put("extraFeePaymentKey", booking.extraFeePaymentKey)
                put("extraFeePaidAt", booking.extraFeePaidAt)
            }
            array.put(obj)
            prefs.edit().putString(KEY_PENDING_ORDERS, array.toString()).apply()
            Log.d(TAG, "📴 Order queued for offline sync: ${booking.id}")
        } catch (e: Exception) {
            Log.e(TAG, "Enqueue pending order error: ${e.message}")
        }
    }

    private fun enqueuePendingStatus(context: Context, orderId: String, status: String) {
        try {
            val prefs = context.getSharedPreferences(PREF_OFFLINE_SYNC, Context.MODE_PRIVATE)
            val existingJson = prefs.getString(KEY_PENDING_STATUSES, "[]") ?: "[]"
            val array = org.json.JSONArray(existingJson)
            val obj = org.json.JSONObject().apply {
                put("orderId", orderId)
                put("status", status)
                put("timestamp", System.currentTimeMillis())
            }
            array.put(obj)
            prefs.edit().putString(KEY_PENDING_STATUSES, array.toString()).apply()
            Log.d(TAG, "📴 Status queued for offline sync: $orderId -> $status")
        } catch (e: Exception) {
            Log.e(TAG, "Enqueue pending status error: ${e.message}")
        }
    }

    fun drainPendingQueue(context: Context) {
        if (!isNetworkConnected(context)) return
        try {
            val prefs = context.getSharedPreferences(PREF_OFFLINE_SYNC, Context.MODE_PRIVATE)
            val orderJson = prefs.getString(KEY_PENDING_ORDERS, "[]") ?: "[]"
            val orderArr = org.json.JSONArray(orderJson)
            if (orderArr.length() > 0) {
                for (i in 0 until orderArr.length()) {
                    val obj = orderArr.getJSONObject(i)
                    val booking = BookingItem(
                        id = obj.getString("id"),
                        userId = obj.optString("userId", ""),
                        userEmail = obj.optString("userEmail", ""),
                        serviceTrim = obj.optString("serviceTrim", "📅 예약 진료 (예약 O)"),
                        serviceType = obj.optString("serviceType", "병원 진료 동행"),
                        species = obj.optString("species", "강아지"),
                        petName = obj.optString("petName", ""),
                        ownerName = obj.optString("ownerName", "보호자"),
                        ownerPhone = obj.optString("ownerPhone", ""),
                        pickupAddress = obj.optString("pickupAddress", ""),
                        hospitalName = obj.optString("hospitalName", ""),
                        time = obj.optString("time", ""),
                        status = obj.optString("status", "예약 확정 (배차 완료)"),
                        vehicleInfo = obj.optString("vehicleInfo", "발동 케어카"),
                        symptomNote = obj.optString("symptomNote", ""),
                        estimatedPrice = obj.optString("estimatedPrice", "35,000원"),
                        waitingPackageHours = obj.optInt("waitingPackageHours", 0),
                        isCompleted = obj.optBoolean("isCompleted", false),
                        doctorNote = obj.optString("doctorNote", ""),
                        prescription = obj.optString("prescription", ""),
                        receiptImageUri = obj.optString("receiptImageUri").ifEmpty { null },
                        clinicalNoteImageUri = obj.optString("clinicalNoteImageUri").ifEmpty { null },
                        prescriptionImageUri = obj.optString("prescriptionImageUri").ifEmpty { null },
                        bodycamPhotoUri = obj.optString("bodycamPhotoUri").ifEmpty { null },
                        bodycamLiveUrl = obj.optString("bodycamLiveUrl").ifEmpty { null },
                        returnPhotoUri = obj.optString("returnPhotoUri").ifEmpty { null },
                        guardRating = obj.optInt("guardRating", 0),
                        guardReview = obj.optString("guardReview", ""),
                        protectorGuardRating = obj.optInt("protectorGuardRating", 5),
                        protectorGuardReview = obj.optString("protectorGuardReview", ""),
                        petCareNote = obj.optString("petCareNote", ""),
                        doorlockPhotoUri = obj.optString("doorlockPhotoUri").ifEmpty { null },
                        encryptedDoorlock = obj.optString("encryptedDoorlock").ifEmpty { null },
                        doorlockPurged = obj.optBoolean("doorlockPurged", false),
                        usedPoints = obj.optInt("usedPoints", 0),
                        couponId = obj.optString("couponId").ifEmpty { null },
                        multiPetDiscountAmount = obj.optInt("multiPetDiscountAmount", 0),
                        selectedPetList = obj.optString("selectedPetList").ifEmpty { null },
                        familyPhone = obj.optString("familyPhone", ""),
                        petTags = obj.optString("petTags", ""),
                        vetQuestions = obj.optString("vetQuestions", ""),
                        vetAnswers = obj.optString("vetAnswers", ""),
                        dispatchStatus = obj.optString("dispatchStatus", "배차 대기"),
                        assignedGuardName = obj.optString("assignedGuardName", ""),
                        dispatchRejectReason = obj.optString("dispatchRejectReason", ""),
                        trackingToken = obj.optString("trackingToken", ""),
                        estimatedRoundTripKm = obj.optDouble("estimatedRoundTripKm", 0.0).takeIf { !it.isNaN() } ?: 0.0,
                        distanceSurcharge = obj.optInt("distanceSurcharge", 0),
                        proxyConsentAgreed = obj.optBoolean("proxyConsentAgreed", false),
                        vetFeeApprovalLimit = obj.optString("vetFeeApprovalLimit", ""),
                        proxySignatureDataUrl = obj.optString("proxySignatureDataUrl", ""),
                        proxySignedAt = obj.optLong("proxySignedAt", 0L),
                        pickupSafetyChecklist = obj.optString("pickupSafetyChecklist", ""),
                        pickupSafetyNote = obj.optString("pickupSafetyNote", ""),
                        pickupSafetyCheckedAt = obj.optLong("pickupSafetyCheckedAt", 0L),
                        doorlockLiabilityAgreed = obj.optBoolean("doorlockLiabilityAgreed", false),
                        doorlockSignatureDataUrl = obj.optString("doorlockSignatureDataUrl", ""),
                        doorlockSignedAt = obj.optLong("doorlockSignedAt", 0L),
                        extraFeeAmount = obj.optInt("extraFeeAmount", 0),
                        extraFeeReason = obj.optString("extraFeeReason", ""),
                        extraFeePaid = obj.optBoolean("extraFeePaid", false),
                        extraFeePaymentKey = obj.optString("extraFeePaymentKey", ""),
                        extraFeePaidAt = obj.optLong("extraFeePaidAt", 0L)
                    )
                    syncOrderToCloud(booking, context)
                }
                prefs.edit().putString(KEY_PENDING_ORDERS, "[]").apply()
                Log.d(TAG, "📴 Drained and uploaded ${orderArr.length()} offline pending orders.")
            }

            val statusJson = prefs.getString(KEY_PENDING_STATUSES, "[]") ?: "[]"
            val statusArr = org.json.JSONArray(statusJson)
            if (statusArr.length() > 0) {
                ensureFirebaseAuthSession {
                    for (i in 0 until statusArr.length()) {
                        val obj = statusArr.getJSONObject(i)
                        val orderId = obj.getString("orderId")
                        val status = obj.getString("status")
                        firestore.collection(ORDERS_COLLECTION).document(orderId)
                            .update("status", status, "updatedAt", System.currentTimeMillis())
                    }
                    prefs.edit().putString(KEY_PENDING_STATUSES, "[]").apply()
                    Log.d(TAG, "📴 Drained and updated ${statusArr.length()} offline pending statuses.")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Drain pending queue error: ${e.message}")
        }
    }

    private val backgroundSyncExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()

    /**
     * 1. 신규 배차/진료 예약 오더를 Cloud Firestore로 업로드 및 동기화 (오프라인 큐 보증 + 백그라운드 이미지 인코딩)
     */
    fun syncOrderToCloud(
        booking: BookingItem,
        context: Context? = null,
        preserveExistingOwner: Boolean = false,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        val appContext = context?.applicationContext
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        backgroundSyncExecutor.execute {
            try {
                val encodedReceipt = if (appContext != null) encodeImageUriToDataUrl(appContext, booking.receiptImageUri) else booking.receiptImageUri
                val encodedClinicalNote = if (appContext != null) encodeImageUriToDataUrl(appContext, booking.clinicalNoteImageUri) else booking.clinicalNoteImageUri
                val encodedPrescription = if (appContext != null) encodeImageUriToDataUrl(appContext, booking.prescriptionImageUri) else booking.prescriptionImageUri
                val encodedBodycam = if (appContext != null) encodeImageUriToDataUrl(appContext, booking.bodycamPhotoUri) else booking.bodycamPhotoUri
                val encodedReturnPhoto = if (appContext != null) encodeImageUriToDataUrl(appContext, booking.returnPhotoUri) else booking.returnPhotoUri
                val encodedDoorlock = if (appContext != null) encodeImageUriToDataUrl(appContext, booking.doorlockPhotoUri) else booking.doorlockPhotoUri

                val encodedExtraReceipts = booking.extraReceiptImageUris
                    .filter { it.isNotBlank() }
                    .take(4)
                    .mapNotNull { uri ->
                        if (appContext != null) encodeImageUriToDataUrl(appContext, uri) else uri
                    }
                    .filter { it.isNotBlank() }
                val encodedExtraPrescriptions = booking.extraPrescriptionImageUris
                    .filter { it.isNotBlank() }
                    .take(4)
                    .mapNotNull { uri ->
                        if (appContext != null) encodeImageUriToDataUrl(appContext, uri) else uri
                    }
                    .filter { it.isNotBlank() }

                val trackingToken = getOrCreateTrackingToken(booking)
                val encodedPickupPhoto = (if (appContext != null) encodeImageUriToDataUrl(appContext, booking.pickupPhotoUri) else booking.pickupPhotoUri) ?: ""

                ensureFirebaseAuthSession {
                    try {
                        val authUid = try {
                            com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid ?: ""
                        } catch (_: Exception) { "" }

                        val safePetName = booking.petName.trim().take(60)
                        val safeOwnerName = booking.ownerName.trim().take(60)
                        val safeOwnerPhone = booking.ownerPhone.trim().take(30)
                        val safePickupAddress = booking.pickupAddress.trim().take(240)
                        val safeHospitalName = booking.hospitalName.trim().take(120)
                        val safeStatus = booking.status.trim().take(120)
                        val safeSymptomNote = booking.symptomNote.take(1000)
                        val safeGuardReview = booking.guardReview.take(1000)
                        val safeDispatchStatus = booking.dispatchStatus.ifBlank { "배차 대기" }.take(40)
                        val safeSettledRequestId = booking.settledRequestId.take(80)
                        val safeExtraFeeReason = booking.extraFeeReason.take(200)
                        val safeExtraFeePaymentKey = booking.extraFeePaymentKey.take(160)

                        val orderMap = hashMapOf<String, Any>(
                            "id" to booking.id,
                            "userId" to booking.userId,
                            "userEmail" to booking.userEmail,
                            "serviceTrim" to booking.serviceTrim,
                            "serviceType" to booking.serviceType,
                            "species" to booking.species,
                            "petName" to safePetName,
                            "ownerName" to safeOwnerName,
                            "ownerPhone" to safeOwnerPhone,
                            "pickupAddress" to safePickupAddress,
                            "hospitalName" to safeHospitalName,
                            "time" to booking.time,
                            "status" to safeStatus,
                            "vehicleInfo" to booking.vehicleInfo,
                            "symptomNote" to safeSymptomNote,
                            "estimatedPrice" to booking.estimatedPrice,
                            "waitingPackageHours" to booking.waitingPackageHours,
                            "isCompleted" to booking.isCompleted,
                            "doctorNote" to booking.doctorNote,
                            "prescription" to booking.prescription,
                            "receiptImageUri" to (encodedReceipt ?: ""),
                            "clinicalNoteImageUri" to (encodedClinicalNote ?: ""),
                            "prescriptionImageUri" to (encodedPrescription ?: ""),
                            "bodycamPhotoUri" to (encodedBodycam ?: ""),
                            "bodycamLiveUrl" to (booking.bodycamLiveUrl ?: ""),
                            "returnPhotoUri" to (encodedReturnPhoto ?: ""),
                            "pickupPhotoUri" to encodedPickupPhoto,
                            "extraReceiptImageUris" to encodedExtraReceipts,
                            "extraPrescriptionImageUris" to encodedExtraPrescriptions,
                            "guardRating" to booking.guardRating,
                            "guardReview" to safeGuardReview,
                            "protectorGuardRating" to booking.protectorGuardRating,
                            "protectorGuardReview" to booking.protectorGuardReview,
                            "petCareNote" to booking.petCareNote,
                            "doorlockPhotoUri" to (encodedDoorlock ?: ""),
                            "encryptedDoorlock" to (booking.encryptedDoorlock ?: ""),
                            "doorlockPurged" to booking.doorlockPurged,
                            "usedPoints" to booking.usedPoints,
                            "couponId" to (booking.couponId ?: ""),
                            "multiPetDiscountAmount" to booking.multiPetDiscountAmount,
                            "selectedPetList" to (booking.selectedPetList ?: ""),
                            "familyPhone" to booking.familyPhone,
                            "petTags" to booking.petTags,
                            "vetQuestions" to booking.vetQuestions,
                            "vetAnswers" to booking.vetAnswers,
                            "dispatchStatus" to safeDispatchStatus,
                            "assignedGuardName" to booking.assignedGuardName,
                            "dispatchRejectReason" to booking.dispatchRejectReason,
                            "trackingToken" to trackingToken,
                            "hospitalArrivedAt" to booking.hospitalArrivedAt,
                            "extraWaitingMinutes" to booking.extraWaitingMinutes,
                            "isSettled" to booking.isSettled,
                            "settledRequestId" to safeSettledRequestId,
                            "estimatedRoundTripKm" to booking.estimatedRoundTripKm,
                            "distanceSurcharge" to booking.distanceSurcharge,
                            "proxyConsentAgreed" to booking.proxyConsentAgreed,
                            "vetFeeApprovalLimit" to booking.vetFeeApprovalLimit,
                            "proxySignatureDataUrl" to booking.proxySignatureDataUrl,
                            "proxySignedAt" to booking.proxySignedAt,
                            "pickupSafetyChecklist" to booking.pickupSafetyChecklist,
                            "pickupSafetyNote" to booking.pickupSafetyNote,
                            "pickupSafetyCheckedAt" to booking.pickupSafetyCheckedAt,
                            "doorlockLiabilityAgreed" to booking.doorlockLiabilityAgreed,
                            "doorlockSignatureDataUrl" to booking.doorlockSignatureDataUrl,
                            "doorlockSignedAt" to booking.doorlockSignedAt,
                            "extraFeeAmount" to booking.extraFeeAmount,
                            "extraFeeReason" to safeExtraFeeReason,
                            "extraFeePaid" to booking.extraFeePaid,
                            "extraFeePaymentKey" to safeExtraFeePaymentKey,
                            "extraFeePaidAt" to booking.extraFeePaidAt,
                            "createdAt" to (if (booking.createdAt > 0L) booking.createdAt else System.currentTimeMillis()),
                            "updatedAt" to System.currentTimeMillis(),
                        )
                        if (!preserveExistingOwner && authUid.isNotBlank()) {
                            orderMap["authUid"] = authUid
                            orderMap["ownerAuthUid"] = authUid
                        }

                        firestore.collection(ORDERS_COLLECTION)
                            .document(booking.id)
                            .set(orderMap, SetOptions.merge())
                            .addOnSuccessListener {
                                Log.d(TAG, "Order synced to Firestore: ${booking.id}")
                                syncPublicTrackingSnapshot(
                                    booking = booking.copy(trackingToken = trackingToken),
                                    preserveExistingOwner = preserveExistingOwner
                                )
                                mainHandler.post { onComplete?.invoke(true) }
                            }
                            .addOnFailureListener { e ->
                                Log.e(TAG, "Failed to sync order: ${e.message}")
                                logNonFatal("syncOrderToCloud", e)
                                if (appContext != null) enqueuePendingOrder(appContext, booking)
                                mainHandler.post { onComplete?.invoke(false) }
                            }
                    } catch (e: Exception) {
                        Log.e(TAG, "Firestore sync exception: ${e.message}")
                        if (appContext != null) enqueuePendingOrder(appContext, booking)
                        mainHandler.post { onComplete?.invoke(false) }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Firestore sync exception: ${e.message}")
                if (appContext != null) enqueuePendingOrder(appContext, booking)
                mainHandler.post { onComplete?.invoke(false) }
            }
        }
    }

    /**
     * 1-2. 오더 취소/삭제 (보호자 실수 취소 또는 관리자 삭제 시 Firestore에서 즉시 제거)
     */
    fun deleteOrderFromCloud(orderId: String, onComplete: ((Boolean) -> Unit)? = null) {
        try {
            firestore.collection(ORDERS_COLLECTION)
                .document(orderId)
                .delete()
                .addOnSuccessListener {
                    Log.d(TAG, "Order successfully deleted from Firestore: $orderId")
                    onComplete?.invoke(true)
                }
                .addOnFailureListener { e ->
                    Log.e(TAG, "Failed to delete order from Firestore: ${e.message}")
                    onComplete?.invoke(false)
                }
        } catch (e: Exception) {
            Log.e(TAG, "Delete order exception: ${e.message}")
            onComplete?.invoke(false)
        }
    }

    /**
     * 1-2b. 🗑️ 보호자 예약 취소 사유 기록 및 관리자·가드 실시간 동기화
     * - Firestore 문서를 삭제하지 않고 CANCELLED + cancelReason으로 기록하여 관리자 포털에서 취소 통계 추적 가능
     */
    fun cancelOrderWithReasonToCloud(
        orderId: String,
        cancelReason: String,
        booking: BookingItem? = null,
        onResultWithMessage: ((Boolean, String) -> Unit)? = null,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        val cleanReason = cancelReason.trim().ifBlank { "보호자 직접 취소" }.take(120)
        val statusText = "❌ 예약 취소 (${cleanReason.take(36)})"
        ensureFirebaseAuthSession {
            try {
                val now = System.currentTimeMillis()
                val docRef = firestore.collection(ORDERS_COLLECTION).document(orderId)
                val payload = hashMapOf<String, Any>(
                    "status" to statusText,
                    "dispatchStatus" to "CANCELLED",
                    "cancelReason" to cleanReason,
                    "cancelledAt" to now,
                    "isCompleted" to true,
                    "pointsRefunded" to true,
                    "encryptedDoorlock" to FieldValue.delete(),
                    "doorlockPassword" to FieldValue.delete(),
                    "doorlockPhotoUri" to FieldValue.delete(),
                    "doorlockPurged" to true,
                    "updatedAt" to now
                )
                firestore.runTransaction { tx ->
                    val snap = tx.get(docRef)
                    if (snap.exists()) {
                        val existingStatus = snap.getString("status").orEmpty()
                        val existingDispatch = snap.getString("dispatchStatus").orEmpty()
                        val existingCompleted = snap.getBoolean("isCompleted") ?: false
                        val alreadyCancelled = existingDispatch.equals("CANCELLED", ignoreCase = true) ||
                            existingDispatch.equals("REFUNDED", ignoreCase = true) ||
                            existingStatus.contains("취소") || existingStatus.contains("환불")
                        if (alreadyCancelled) {
                            throw IllegalStateException("이미 취소 또는 환불 처리된 예약입니다.")
                        }
                        val canCancel = com.baldong.app.domain.BookingPricingEngine.isFreeCancellationAllowed(
                            status = existingStatus,
                            isCompleted = existingCompleted,
                            dispatchStatus = existingDispatch
                        )
                        if (!canCancel) {
                            throw IllegalStateException("이미 담당 가드가 배차를 수락하여 무료 취소가 불가합니다. 고객센터(010-3786-5394)로 문의해 주세요.")
                        }
                    }
                    tx.set(docRef, payload, SetOptions.merge())
                    true
                }
                    .addOnSuccessListener {
                        Log.d(TAG, "Order cancelled with reason: $orderId -> $cleanReason")
                        if (booking != null) {
                            syncPublicTrackingSnapshot(
                                booking.copy(
                                    status = statusText,
                                    dispatchStatus = "CANCELLED",
                                    isCompleted = true
                                )
                            )
                        } else {
                            val token = "TRK_" + orderId.replace(Regex("[^a-zA-Z0-9]"), "") + "_BALDONG"
                            if (token.length >= 12) {
                                firestore.collection("public_tracking")
                                    .document(token)
                                    .set(
                                        hashMapOf<String, Any>(
                                            "status" to statusText,
                                            "dispatchStatus" to "CANCELLED",
                                            "isCompleted" to true,
                                            "updatedAt" to now
                                        ),
                                        SetOptions.merge()
                                    )
                            }
                        }
                        onResultWithMessage?.invoke(true, "예약이 정상 취소되었습니다.")
                        onComplete?.invoke(true)
                    }
                    .addOnFailureListener { e ->
                        val reason = e.message?.takeIf {
                            it.contains("이미") || it.contains("가드") || it.contains("취소")
                        } ?: "네트워크 오류로 취소에 실패했습니다. 잠시 후 다시 시도해 주세요."
                        Log.e(TAG, "cancelOrderWithReasonToCloud failed: ${e.message}")
                        onResultWithMessage?.invoke(false, reason)
                        onComplete?.invoke(false)
                    }
            } catch (e: Exception) {
                Log.e(TAG, "cancelOrderWithReasonToCloud exception: ${e.message}")
                onResultWithMessage?.invoke(false, "예약 취소 처리 중 오류가 발생했습니다.")
                onComplete?.invoke(false)
            }
        }
    }

    /**
     * 1-3. 🔒 케어 완료 후 자택 도어락 비번 및 출입 정보 자동 영구 파기 (개인정보보호법 및 ISMS-P 준수)
     */
    fun purgeDoorlockFromCloud(orderId: String, onComplete: ((Boolean) -> Unit)? = null) {
        ensureFirebaseAuthSession {
            try {
                firestore.collection(ORDERS_COLLECTION)
                    .document(orderId)
                    .update(
                        mapOf(
                            "encryptedDoorlock" to FieldValue.delete(),
                            "doorlockPassword" to FieldValue.delete(),
                            "doorlockPhotoUri" to FieldValue.delete(),
                            "doorlockPurged" to true,
                            "doorlockPurgedAt" to System.currentTimeMillis()
                        )
                    )
                    .addOnSuccessListener {
                        Log.d(TAG, "🔒 Doorlock sensitive data successfully purged for order: $orderId")
                        onComplete?.invoke(true)
                    }
                    .addOnFailureListener { e ->
                        Log.e(TAG, "Failed to purge doorlock data: ${e.message}")
                        onComplete?.invoke(false)
                    }
            } catch (e: Exception) {
                Log.e(TAG, "purgeDoorlockFromCloud exception: ${e.message}")
                onComplete?.invoke(false)
            }
        }
    }

    /**
     * 2. 가드 이동 6단계 동선 상태 실시간 업데이트 및 보호자 푸시 알림 트리거 (오프라인 큐 보증)
     */
    fun updateOrderStatus(context: Context, orderId: String, newStatus: String, petName: String = "아이") {
        ensureFirebaseAuthSession {
            try {
                val now = System.currentTimeMillis()
                val isCompletedStatus = newStatus.contains("완료") && (newStatus.contains("귀가") || newStatus.contains("케어 완료"))
                firestore.collection(ORDERS_COLLECTION)
                    .document(orderId)
                    .update(
                        "status", newStatus,
                        "isCompleted", isCompletedStatus,
                        "updatedAt", now,
                    )
                    .addOnSuccessListener {
                        Log.d(TAG, "Order status updated: $orderId -> $newStatus")
                        // 가족 실시간 추적 공개 문서에도 최신 상태 반영 (공유 토큰과 동일 키 사용)
                        val token = "TRK_${orderId.replace("[^a-zA-Z0-9]".toRegex(), "")}_BALDONG"
                        firestore.collection("public_tracking").document(token)
                            .set(
                                mapOf(
                                    "status" to newStatus,
                                    "isCompleted" to isCompletedStatus,
                                    "updatedAt" to now
                                ),
                                SetOptions.merge()
                            )
                        // 원격 보호자 푸시 알림은 Cloud Functions(FCM)에서 발송되므로 가드 본인 폰 로컬 알림 중복 제거
                        try {
                            com.baldong.app.widget.BaldongAppWidgetProvider.updateAllWidgets(context)
                        } catch (we: Exception) {
                            Log.e(TAG, "Widget update failed: ${we.message}")
                        }
                    }
                    .addOnFailureListener {
                        enqueuePendingStatus(context, orderId, newStatus)
                    }
            } catch (e: Exception) {
                Log.e(TAG, "Update order status failed: ${e.message}")
                enqueuePendingStatus(context, orderId, newStatus)
            }
        }
    }

    fun buildGuardLiveDocId(guardName: String): String {
        val sanitized = guardName.trim().replace("[^a-zA-Z0-9_가-힣]".toRegex(), "_")
        return if (sanitized.isBlank()) CAR_DOC_ID else "guard_$sanitized"
    }

    /**
     * 1호차(박찬헌 가드 / guard1 / driver) 여부를 판별.
     * 다중 가드(2·3호차+) 동시 운행 시 2·3호차가 레거시 1호차 문서(ray_care_car)를 덮어쓰지 않도록 격리한다.
     */
    internal fun isPrimaryGuard1(accountDocId: String, guardName: String): Boolean {
        val normId = accountDocId.trim().replace("_", "").lowercase()
        val cleanName = guardName.trim()
        return normId == "guard1" ||
            normId == "driver" ||
            cleanName.contains("박찬헌") ||
            cleanName.contains("1호")
    }

    /**
     * 3. 가드 실시간 GPS 좌표를 Firestore로 영구 전송 (1·2·3호차+ 가드 ID별 전용 문서 + track.html 이름 문서 병행 저장)
     */
    fun updateGuardLiveGps(
        lat: Double,
        lng: Double,
        guardName: String = "박찬헌 가드",
        carPlate: String = "부산 38가 5394",
        isOnline: Boolean = true,
        guardDocId: String = ""
    ) {
        if (!lat.isFinite() || !lng.isFinite() || lat !in 33.0..39.0 || lng !in 124.0..132.0) {
            Log.w(TAG, "Skipping out-of-bounds guard GPS upload: lat=$lat, lng=$lng")
            return
        }
        ensureFirebaseAuthSession {
            try {
                val now = System.currentTimeMillis()
                val safeGuardName = guardName.trim().take(60)
                val safeCarPlate = carPlate.trim().take(40)
                val accountDocId = resolveGuardAccountDocId(guardDocId, safeGuardName)
                val gpsData = hashMapOf(
                    "guardId" to accountDocId,
                    "lat" to lat,
                    "lng" to lng,
                    "guardName" to safeGuardName,
                    "carPlate" to safeCarPlate,
                    "isOnline" to isOnline,
                    "updatedAt" to now,
                )

                // 1) 다중 가드(guard1/guard2/guard3...) 정식 ID 전용 GPS 문서
                firestore.collection(GUARD_LIVE_COLLECTION)
                    .document(accountDocId)
                    .set(gpsData, SetOptions.merge())
                    .addOnSuccessListener {
                        Log.d(TAG, "Guard GPS synced [$accountDocId]: $lat, $lng (online=$isOnline)")
                    }

                // 2) 보호자 실시간 추적 웹(track.html) 호환용 가드명 기반 GPS 문서
                val guardLiveDocId = buildGuardLiveDocId(guardName)
                if (guardLiveDocId != accountDocId) {
                    firestore.collection(GUARD_LIVE_COLLECTION)
                        .document(guardLiveDocId)
                        .set(gpsData, SetOptions.merge())
                }

                // 3) 레거시 단일 차량 문서(ray_care_car)는 1호차일 때만 미러링 (2·3호차 덮어쓰기 원천 차단)
                if (isPrimaryGuard1(accountDocId, guardName)) {
                    firestore.collection(GUARD_LIVE_COLLECTION)
                        .document(CAR_DOC_ID)
                        .set(gpsData, SetOptions.merge())
                }
            } catch (e: Exception) {
                Log.e(TAG, "Guard GPS sync failed: ${e.message}")
            }
        }
    }

    private fun resolveGuardAccountDocId(guardDocId: String, guardName: String): String {
        val cleanDocId = guardDocId.trim()
        if (cleanDocId.isNotBlank()) return cleanDocId
        val resolved = com.baldong.app.util.AuthSecurityHelper.resolveGuardForBooking(guardName, null)
        if (resolved.id.isNotBlank() && resolved.name.replace("가드", "").trim() == guardName.replace("가드", "").trim()) {
            return resolved.id
        }
        return guardName.replace("[^a-zA-Z0-9_가-힣]".toRegex(), "_").ifBlank { "guard_unknown" }
    }

    private fun parseGuardAccountDoc(doc: com.google.firebase.firestore.DocumentSnapshot): com.baldong.app.util.AuthSecurityHelper.GuardProfile? {
        val name = (doc.getString("guardName") ?: doc.getString("name") ?: "").trim()
        val isDeleted = doc.getBoolean("deleted") == true
        val accountId = (doc.getString("accountId") ?: "").trim()
        val phone = (doc.getString("phone") ?: "").trim()
        val carPlate = (doc.getString("carPlate") ?: doc.getString("plate") ?: "").trim()
        val bankAccount = (doc.getString("bankAccount") ?: "").trim()
        val title = (doc.getString("title") ?: "").trim()
        val passwordHash = (doc.getString("passwordHash") ?: "").trim()
        val customPin = (doc.getString("guardPin") ?: doc.getString("password") ?: "").trim()
        val netEarnings = (doc.get("netEarnings") as? Number)?.toInt()

        if (name.isBlank() && !isDeleted && accountId.isBlank()) return null
        val loginIds = listOfNotNull(
            accountId.takeIf { it.isNotBlank() },
            doc.id.takeIf { it.isNotBlank() }
        ).distinct()

        return com.baldong.app.util.AuthSecurityHelper.GuardProfile(
            id = doc.id,
            loginIds = loginIds,
            name = name,
            title = title,
            phone = phone,
            plateNumber = carPlate,
            vehicleLabel = com.baldong.app.util.AuthSecurityHelper.buildVehicleLabel(carPlate),
            bankAccount = bankAccount,
            netEarningsOverride = netEarnings,
            passwordHash = passwordHash,
            customPinPlain = customPin,
            isDeleted = isDeleted
        )
    }

    /**
     * ☁️ Firestore `guard_accounts` 1회 조회 및 AuthSecurityHelper 동적 디렉토리 갱신
     */
    fun fetchGuardAccountsOnce(onComplete: (List<com.baldong.app.util.AuthSecurityHelper.GuardProfile>) -> Unit) {
        try {
            firestore.collection("guard_accounts")
                .get()
                .addOnSuccessListener { snap ->
                    val parsed = snap.documents.mapNotNull { parseGuardAccountDoc(it) }
                    if (parsed.isNotEmpty()) {
                        com.baldong.app.util.AuthSecurityHelper.updateCloudGuardDirectory(parsed)
                    }
                    onComplete(com.baldong.app.util.AuthSecurityHelper.guardDirectory)
                }
                .addOnFailureListener {
                    onComplete(com.baldong.app.util.AuthSecurityHelper.guardDirectory)
                }
        } catch (_: Exception) {
            onComplete(com.baldong.app.util.AuthSecurityHelper.guardDirectory)
        }
    }

    /**
     * ☁️ Firestore `guard_accounts` 실시간 리스너 (웹 관리자 이름·차량·적립금·신규가드 수정 즉시 반영)
     */
    fun listenToGuardAccounts(
        onUpdated: (List<com.baldong.app.util.AuthSecurityHelper.GuardProfile>) -> Unit
    ): ListenerRegistration? {
        return try {
            firestore.collection("guard_accounts")
                .addSnapshotListener { snap, error ->
                    if (error != null || snap == null) return@addSnapshotListener
                    val parsed = snap.documents.mapNotNull { parseGuardAccountDoc(it) }
                    if (parsed.isNotEmpty()) {
                        com.baldong.app.util.AuthSecurityHelper.updateCloudGuardDirectory(parsed)
                    }
                    onUpdated(com.baldong.app.util.AuthSecurityHelper.guardDirectory)
                }
        } catch (e: Exception) {
            Log.e(TAG, "listenToGuardAccounts error: ${e.message}")
            null
        }
    }

    /**
     * 🟢 가드 출근/운행 가능 상태(ON/OFF) 및 최근 위치 동기화 (1·2·3호차+ 개별 격리)
     */
    fun updateGuardDutyStatus(
        guardName: String,
        carPlate: String,
        isOnline: Boolean,
        lat: Double,
        lng: Double,
        guardDocId: String = "",
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        ensureFirebaseAuthSession {
            try {
                val now = System.currentTimeMillis()
                val safeGuardName = guardName.trim().take(60)
                val safeCarPlate = carPlate.trim().take(40)
                val accountDocId = resolveGuardAccountDocId(guardDocId, safeGuardName)
                val liveData = hashMapOf(
                    "guardId" to accountDocId,
                    "lat" to lat,
                    "lng" to lng,
                    "guardName" to safeGuardName,
                    "carPlate" to safeCarPlate,
                    "isOnline" to isOnline,
                    "updatedAt" to now
                )

                val tasks = mutableListOf<com.google.android.gms.tasks.Task<Void>>()

                // 1) 다중 가드 정식 ID 문서 (guard1 / guard2 / guard3 ...)
                val liveTask = firestore.collection(GUARD_LIVE_COLLECTION)
                    .document(accountDocId)
                    .set(liveData, SetOptions.merge())
                    .addOnFailureListener { e ->
                        Log.e(TAG, "updateGuardDutyStatus live error [$accountDocId]: ${e.message}")
                    }
                tasks.add(liveTask)

                // 2) 보호자 실시간 추적 웹(track.html) 호환용 가드명 기반 문서
                val guardLiveDocId = buildGuardLiveDocId(safeGuardName)
                if (guardLiveDocId != accountDocId) {
                    tasks.add(
                        firestore.collection(GUARD_LIVE_COLLECTION)
                            .document(guardLiveDocId)
                            .set(liveData, SetOptions.merge())
                    )
                }

                // 3) 레거시 단일 차량 문서(ray_care_car)는 1호차만 미러링 (2·3호차 덮어쓰기 차단)
                if (isPrimaryGuard1(accountDocId, safeGuardName)) {
                    tasks.add(
                        firestore.collection(GUARD_LIVE_COLLECTION)
                            .document(CAR_DOC_ID)
                            .set(liveData, SetOptions.merge())
                    )
                }

                // 4) guard_accounts에 isOnline + isOnDuty 동시 동기화 (서버 스마트 배차 푸시 isOnDuty 기준 일치)
                val accountTask = firestore.collection("guard_accounts")
                    .document(accountDocId)
                    .set(
                        hashMapOf(
                            "guardName" to safeGuardName,
                            "carPlate" to safeCarPlate,
                            "isOnline" to isOnline,
                            "isOnDuty" to isOnline,
                            "lat" to lat,
                            "lng" to lng,
                            "updatedAt" to now
                        ),
                        SetOptions.merge()
                    )
                    .addOnFailureListener { e ->
                        Log.e(TAG, "updateGuardDutyStatus account error [$accountDocId]: ${e.message}")
                    }
                tasks.add(accountTask)

                com.google.android.gms.tasks.Tasks.whenAllComplete(tasks)
                    .addOnCompleteListener {
                        onComplete?.invoke(liveTask.isSuccessful || accountTask.isSuccessful)
                    }
            } catch (e: Exception) {
                Log.e(TAG, "updateGuardDutyStatus error: ${e.message}")
                onComplete?.invoke(false)
            }
        }
    }

    /**
     * 3-2. 📹 가드 유튜브 RTMPS 바디캠 실시간 송출 상태 및 시청 URL 동기화
     * - 스트림 키(비밀키)는 절대 Firestore에 올리지 않고, 시청용 URL과 LIVE 여부만 동기화합니다.
     * - firestore.rules 준수: guard_live 필수 필드(lat, lng, guardName<=60, carPlate<=40) 포함.
     */
    fun syncBodycamLiveStatus(
        orderIds: List<String>,
        watchUrl: String,
        isLive: Boolean,
        guardAccountId: String = "guard1",
        guardName: String = "박찬헌 가드",
        carPlate: String = "발동 케어카 1호",
        lat: Double = 35.1576,
        lng: Double = 129.0591,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        ensureFirebaseAuthSession {
            try {
                val now = System.currentTimeMillis()
                val safeUrl = watchUrl.trim().take(500)
                val safeGuardName = guardName.trim().ifBlank { "박찬헌 가드" }.take(60)
                val safeCarPlate = carPlate.trim().ifBlank { "발동 케어카" }.take(40)
                val accountDocId = resolveGuardAccountDocId(guardAccountId, safeGuardName)

                // 1) 진행 중 배차 오더에 바디캠 시청 URL 및 LIVE 상태 즉시 반영 (송출 종료 시 이전 URL도 즉시 정리)
                orderIds.distinct().filter { it.isNotBlank() }.forEach { oid ->
                    val orderUpdate = hashMapOf<String, Any>(
                        "bodycamLiveActive" to isLive,
                        "bodycamUpdatedAt" to now,
                        "updatedAt" to now
                    )
                    if (safeUrl.isNotBlank() || !isLive) {
                        orderUpdate["bodycamLiveUrl"] = if (isLive) safeUrl else ""
                    }
                    firestore.collection(ORDERS_COLLECTION)
                        .document(oid)
                        .set(orderUpdate, SetOptions.merge())
                }

                // 2) guard_live 실시간 관제 문서에도 바디캠 상태/시청 URL 동기화 (gate96 관제실 즉시 반영)
                val livePayload = hashMapOf<String, Any>(
                    "lat" to lat,
                    "lng" to lng,
                    "guardName" to safeGuardName,
                    "carPlate" to safeCarPlate,
                    "isBodycamLive" to isLive,
                    "bodycamUpdatedAt" to now,
                    "updatedAt" to now
                )
                if (safeUrl.isNotBlank() || !isLive) {
                    livePayload["bodycamLiveUrl"] = if (isLive) safeUrl else ""
                }

                firestore.collection(GUARD_LIVE_COLLECTION)
                    .document(accountDocId)
                    .set(livePayload, SetOptions.merge())
                    .addOnSuccessListener { onComplete?.invoke(true) }
                    .addOnFailureListener { e ->
                        Log.e(TAG, "syncBodycamLiveStatus guard_live error: ${e.message}")
                        onComplete?.invoke(false)
                    }

                val guardLiveDocId = buildGuardLiveDocId(safeGuardName)
                if (guardLiveDocId != accountDocId) {
                    firestore.collection(GUARD_LIVE_COLLECTION)
                        .document(guardLiveDocId)
                        .set(livePayload, SetOptions.merge())
                }

                if (isPrimaryGuard1(accountDocId, safeGuardName)) {
                    firestore.collection(GUARD_LIVE_COLLECTION)
                        .document(CAR_DOC_ID)
                        .set(livePayload, SetOptions.merge())
                }

                if (safeUrl.isNotBlank()) {
                    firestore.collection("guard_accounts")
                        .document(accountDocId)
                        .set(
                            hashMapOf(
                                "guardName" to safeGuardName,
                                "carPlate" to safeCarPlate,
                                "bodycamLiveUrl" to safeUrl,
                                "isBodycamLive" to isLive,
                                "updatedAt" to now
                            ),
                            SetOptions.merge()
                        )
                }
            } catch (e: Exception) {
                Log.e(TAG, "syncBodycamLiveStatus error: ${e.message}")
                onComplete?.invoke(false)
            }
        }
    }

    /**
     * 📹 오더 문서에 bodycamLiveUrl이 아직 복사되지 않았을 때 담당 가드 guard_live 문서에서 실시간 송출 URL 보조 조회
     */
    fun fetchGuardLiveBodycamUrl(
        guardName: String,
        onResult: (String) -> Unit
    ) {
        ensureFirebaseAuthSession {
            try {
                val primaryDocId = buildGuardLiveDocId(guardName).ifBlank { CAR_DOC_ID }
                fun resolveFromDoc(docId: String, allowFallback: Boolean) {
                    firestore.collection(GUARD_LIVE_COLLECTION)
                        .document(docId)
                        .get()
                        .addOnSuccessListener { snap ->
                            val isLive = snap.getBoolean("isBodycamLive") == true
                            val url = snap.getString("bodycamLiveUrl")?.trim().orEmpty()
                            if (isLive && url.isNotBlank()) {
                                onResult(url)
                            } else if (allowFallback && docId != CAR_DOC_ID) {
                                resolveFromDoc(CAR_DOC_ID, allowFallback = false)
                            } else {
                                onResult("")
                            }
                        }
                        .addOnFailureListener {
                            if (allowFallback && docId != CAR_DOC_ID) {
                                resolveFromDoc(CAR_DOC_ID, allowFallback = false)
                            } else {
                                onResult("")
                            }
                        }
                }
                resolveFromDoc(primaryDocId, allowFallback = primaryDocId != CAR_DOC_ID)
            } catch (e: Exception) {
                Log.e(TAG, "fetchGuardLiveBodycamUrl error: ${e.message}")
                onResult("")
            }
        }
    }

    private fun parseOrderDocument(doc: com.google.firebase.firestore.DocumentSnapshot): BookingItem? {
        return try {
            BookingItem(
                id = doc.getString("id") ?: doc.id,
                userId = doc.getString("userId") ?: "",
                userEmail = doc.getString("userEmail") ?: "",
                serviceTrim = doc.getString("serviceTrim") ?: "📅 예약 진료 (예약 O)",
                serviceType = doc.getString("serviceType") ?: "병원 진료 동행",
                species = doc.getString("species") ?: "강아지",
                petName = doc.getString("petName") ?: "아이",
                ownerName = doc.getString("ownerName") ?: "보호자",
                ownerPhone = doc.getString("ownerPhone") ?: "",
                pickupAddress = doc.getString("pickupAddress") ?: "",
                hospitalName = doc.getString("hospitalName") ?: "동물병원",
                time = doc.getString("time") ?: "",
                status = doc.getString("status") ?: "예약 확정",
                vehicleInfo = doc.getString("vehicleInfo") ?: "발동 케어카",
                symptomNote = doc.getString("symptomNote") ?: "",
                estimatedPrice = doc.getString("estimatedPrice") ?: "35,000원",
                waitingPackageHours = (doc.getLong("waitingPackageHours") ?: 0L).toInt(),
                isCompleted = doc.getBoolean("isCompleted") ?: false,
                doctorNote = doc.getString("doctorNote") ?: "",
                prescription = doc.getString("prescription") ?: "",
                receiptImageUri = doc.getString("receiptImageUri"),
                clinicalNoteImageUri = doc.getString("clinicalNoteImageUri"),
                prescriptionImageUri = doc.getString("prescriptionImageUri"),
                bodycamPhotoUri = doc.getString("bodycamPhotoUri"),
                bodycamLiveUrl = doc.getString("bodycamLiveUrl"),
                returnPhotoUri = doc.getString("returnPhotoUri"),
                pickupPhotoUri = doc.getString("pickupPhotoUri")?.ifBlank { null },
                extraReceiptImageUris = (doc.get("extraReceiptImageUris") as? List<*>)
                    ?.mapNotNull { it?.toString()?.takeIf { s -> s.isNotBlank() } }
                    ?: emptyList(),
                extraPrescriptionImageUris = (doc.get("extraPrescriptionImageUris") as? List<*>)
                    ?.mapNotNull { it?.toString()?.takeIf { s -> s.isNotBlank() } }
                    ?: emptyList(),
                guardRating = (doc.get("guardRating") as? Number)?.toInt() ?: doc.getString("guardRating")?.toIntOrNull() ?: 0,
                guardReview = doc.getString("guardReview") ?: "",
                protectorGuardRating = (doc.get("protectorGuardRating") as? Number)?.toInt() ?: doc.getString("protectorGuardRating")?.toIntOrNull() ?: 5,
                protectorGuardReview = doc.getString("protectorGuardReview") ?: "",
                petCareNote = doc.getString("petCareNote") ?: "",
                doorlockPhotoUri = doc.getString("doorlockPhotoUri"),
                encryptedDoorlock = doc.getString("encryptedDoorlock"),
                doorlockPurged = doc.getBoolean("doorlockPurged") ?: false,
                usedPoints = (doc.get("usedPoints") as? Number)?.toInt() ?: doc.getString("usedPoints")?.toIntOrNull() ?: 0,
                couponId = doc.getString("couponId"),
                multiPetDiscountAmount = (doc.get("multiPetDiscountAmount") as? Number)?.toInt() ?: doc.getString("multiPetDiscountAmount")?.toIntOrNull() ?: 0,
                selectedPetList = doc.getString("selectedPetList"),
                familyPhone = doc.getString("familyPhone") ?: "",
                petTags = doc.getString("petTags") ?: "",
                vetQuestions = doc.getString("vetQuestions") ?: "",
                vetAnswers = doc.getString("vetAnswers") ?: "",
                dispatchStatus = doc.getString("dispatchStatus") ?: "배차 대기",
                assignedGuardName = doc.getString("assignedGuardName") ?: "",
                dispatchRejectReason = doc.getString("dispatchRejectReason") ?: "",
                trackingToken = doc.getString("trackingToken") ?: "",
                hospitalArrivedAt = (doc.get("hospitalArrivedAt") as? Number)?.toLong() ?: 0L,
                extraWaitingMinutes = (doc.get("extraWaitingMinutes") as? Number)?.toInt() ?: 0,
                isSettled = doc.getBoolean("isSettled") ?: false,
                settledRequestId = doc.getString("settledRequestId") ?: "",
                createdAt = (doc.get("createdAt") as? Number)?.toLong() ?: (doc.get("updatedAt") as? Number)?.toLong() ?: 0L,
                estimatedRoundTripKm = (doc.get("estimatedRoundTripKm") as? Number)?.toDouble() ?: 0.0,
                distanceSurcharge = (doc.get("distanceSurcharge") as? Number)?.toInt() ?: 0,
                proxyConsentAgreed = doc.getBoolean("proxyConsentAgreed") ?: false,
                vetFeeApprovalLimit = doc.getString("vetFeeApprovalLimit") ?: "",
                proxySignatureDataUrl = doc.getString("proxySignatureDataUrl") ?: "",
                proxySignedAt = (doc.get("proxySignedAt") as? Number)?.toLong() ?: 0L,
                pickupSafetyChecklist = doc.getString("pickupSafetyChecklist") ?: "",
                pickupSafetyNote = doc.getString("pickupSafetyNote") ?: "",
                pickupSafetyCheckedAt = (doc.get("pickupSafetyCheckedAt") as? Number)?.toLong() ?: 0L,
                doorlockLiabilityAgreed = doc.getBoolean("doorlockLiabilityAgreed") ?: false,
                doorlockSignatureDataUrl = doc.getString("doorlockSignatureDataUrl") ?: "",
                doorlockSignedAt = (doc.get("doorlockSignedAt") as? Number)?.toLong() ?: 0L,
                extraFeeAmount = (doc.get("extraFeeAmount") as? Number)?.toInt() ?: 0,
                extraFeeReason = doc.getString("extraFeeReason") ?: "",
                extraFeePaid = doc.getBoolean("extraFeePaid") ?: false,
                extraFeePaymentKey = doc.getString("extraFeePaymentKey") ?: "",
                extraFeePaidAt = (doc.get("extraFeePaidAt") as? Number)?.toLong() ?: 0L
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * 4. Cloud Firestore의 전체 오더 목록 실시간 스냅샷 리스너
     * - 반드시 Firebase Auth 세션을 확보한 뒤 리스너를 부착하여 콜드 스타트/자동 로그인 시 PERMISSION_DENIED로 리스너가 죽는 현상 방지
     * - 네트워크 순단이나 인증 갱신으로 에러 발생 시 지수 백오프로 자동 재연결
     */
    fun listenToCloudOrders(onOrdersUpdated: (List<BookingItem>) -> Unit): ListenerRegistration? {
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        var disposed = false
        var activeRegistration: ListenerRegistration? = null
        var retryAttempt = 0
        var pendingRetryRunnable: Runnable? = null

        fun attachListener() {
            if (disposed) return
            ensureFirebaseAuthSession {
                if (disposed) return@ensureFirebaseAuthSession
                try {
                    activeRegistration?.remove()
                    activeRegistration = firestore.collection(ORDERS_COLLECTION)
                        .addSnapshotListener { snapshot, error ->
                            if (disposed) return@addSnapshotListener
                            if (error != null) {
                                Log.w(TAG, "listenToCloudOrders failed (attempt=$retryAttempt): ${error.message}")
                                activeRegistration?.remove()
                                activeRegistration = null
                                retryAttempt += 1
                                val backoffMs = (2_000L * retryAttempt.coerceAtMost(6)).coerceAtMost(12_000L)
                                pendingRetryRunnable?.let { mainHandler.removeCallbacks(it) }
                                val retryTask = Runnable { attachListener() }
                                pendingRetryRunnable = retryTask
                                mainHandler.postDelayed(retryTask, backoffMs)
                                return@addSnapshotListener
                            }

                            if (snapshot != null) {
                                retryAttempt = 0
                                val list = snapshot.documents.mapNotNull { parseOrderDocument(it) }
                                mainHandler.post {
                                    if (!disposed) onOrdersUpdated(list)
                                }
                            }
                        }
                } catch (e: Exception) {
                    Log.e(TAG, "listenToCloudOrders error: ${e.message}")
                }
            }
        }

        attachListener()

        return ListenerRegistration {
            disposed = true
            pendingRetryRunnable?.let { mainHandler.removeCallbacks(it) }
            pendingRetryRunnable = null
            activeRegistration?.remove()
            activeRegistration = null
        }
    }

    /**
     * 4-1. 포그라운드 복귀 / 수동 새로고침용 Cloud Firestore 최신 오더 단건 서버 동기화
     */
    fun fetchCloudOrdersOnce(onOrdersLoaded: (List<BookingItem>) -> Unit) {
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        ensureFirebaseAuthSession {
            try {
                firestore.collection(ORDERS_COLLECTION)
                    .get(com.google.firebase.firestore.Source.SERVER)
                    .addOnSuccessListener { snapshot ->
                        val list = snapshot.documents.mapNotNull { parseOrderDocument(it) }
                        mainHandler.post { onOrdersLoaded(list) }
                    }
                    .addOnFailureListener {
                        firestore.collection(ORDERS_COLLECTION)
                            .get()
                            .addOnSuccessListener { fallbackSnap ->
                                val list = fallbackSnap.documents.mapNotNull { parseOrderDocument(it) }
                                mainHandler.post { onOrdersLoaded(list) }
                            }
                    }
            } catch (e: Exception) {
                Log.e(TAG, "fetchCloudOrdersOnce error: ${e.message}")
            }
        }
    }

    /**
     * 5. 가드 차량 실시간 GPS 스냅샷 리스너 (보호자 및 관리자 뷰 - 다중 가드 분리 문서 지원)
     */
    fun listenToGuardGps(
        guardName: String = "",
        onGpsUpdated: (Double, Double) -> Unit
    ): ListenerRegistration? {
        return try {
            val targetDocId = if (guardName.isNotBlank()) buildGuardLiveDocId(guardName) else CAR_DOC_ID
            firestore.collection(GUARD_LIVE_COLLECTION)
                .document(targetDocId)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) return@addSnapshotListener
                    if (snapshot != null && snapshot.exists()) {
                        val lat = snapshot.getDouble("lat") ?: 35.0830000
                        val lng = snapshot.getDouble("lng") ?: 128.8950000
                        onGpsUpdated(lat, lng)
                    } else if (targetDocId != CAR_DOC_ID) {
                        // 하위 버전 가드 앱 호환: 담당 가드 전용 문서가 아직 없을 때만 레거시 문서에서 가드명 일치 시 폴백
                        firestore.collection(GUARD_LIVE_COLLECTION)
                            .document(CAR_DOC_ID)
                            .get()
                            .addOnSuccessListener { legacySnap ->
                                if (legacySnap != null && legacySnap.exists()) {
                                    val legacyGuard = legacySnap.getString("guardName").orEmpty().trim()
                                    if (legacyGuard.isBlank() || legacyGuard == guardName.trim()) {
                                        val lat = legacySnap.getDouble("lat") ?: 35.0830000
                                        val lng = legacySnap.getDouble("lng") ?: 128.8950000
                                        onGpsUpdated(lat, lng)
                                    }
                                }
                            }
                    }
                }
        } catch (e: Exception) {
            Log.e(TAG, "listenToGuardGps error: ${e.message}")
            null
        }
    }

    /**
     * 5-1. 가드 차량 상세 관제 정보 (가드명, 차량번호, Lat, Lng, 수신시각) 실시간 스냅샷 리스너
     */
    fun listenToGuardGpsDetails(
        guardName: String = "",
        onGpsUpdated: (guardName: String, carPlate: String, lat: Double, lng: Double, updatedAt: Long) -> Unit
    ): ListenerRegistration? {
        return try {
            val targetDocId = if (guardName.isNotBlank()) buildGuardLiveDocId(guardName) else CAR_DOC_ID
            firestore.collection(GUARD_LIVE_COLLECTION)
                .document(targetDocId)
                .addSnapshotListener { snapshot, error ->
                    if ((error != null) || (snapshot == null) || !snapshot.exists()) return@addSnapshotListener
                    val lat = snapshot.getDouble("lat") ?: 35.0830000
                    val lng = snapshot.getDouble("lng") ?: 128.8950000
                    val resolvedGuardName = snapshot.getString("guardName") ?: guardName.ifBlank { "박찬헌 가드" }
                    val carPlate = snapshot.getString("carPlate") ?: "부산 38가 5394"
                    val updatedAt = snapshot.getLong("updatedAt") ?: System.currentTimeMillis()
                    onGpsUpdated(resolvedGuardName, carPlate, lat, lng, updatedAt)
                }
        } catch (e: Exception) {
            Log.e(TAG, "listenToGuardGpsDetails error: ${e.message}")
            null
        }
    }

    /**
     * 🗺️ 관리자가 수동 조정한 동물병원 핀 좌표 실시간 클라우드 동기화 리스너
     */
    fun listenToHospitalPinCoords(onCoordsUpdated: (Map<String, Pair<Double, Double>>) -> Unit): ListenerRegistration? {
        return try {
            firestore.collection("hospital_pin_coords")
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) return@addSnapshotListener
                    val map = mutableMapOf<String, Pair<Double, Double>>()
                    for (doc in snapshot.documents) {
                        val key = doc.id
                        val lat = doc.getDouble("lat")
                        val lng = doc.getDouble("lng")
                        val name = doc.getString("name") ?: ""
                        if (lat != null && lng != null && lat > 1.0 && lng > 1.0) {
                            map[key] = Pair(lat, lng)
                            if (name.isNotBlank()) {
                                map[name] = Pair(lat, lng)
                            }
                        }
                    }
                    onCoordsUpdated(map)
                }
        } catch (e: Exception) {
            Log.e(TAG, "listenToHospitalPinCoords error: ${e.message}")
            null
        }
    }

    /**
     * 🏦 가드 기사님 정산 계좌번호 클라우드 Firestore 실시간 저장
     */
    fun saveGuardBankAccountToCloud(
        guardName: String,
        carPlate: String,
        bankAccount: String,
        guardDocId: String = ""
    ) {
        ensureFirebaseAuthSession {
            try {
                val accountDocId = resolveGuardAccountDocId(guardDocId, guardName)
                val data = hashMapOf(
                    "guardName" to guardName,
                    "carPlate" to carPlate,
                    "bankAccount" to bankAccount,
                    "updatedAt" to System.currentTimeMillis()
                )
                firestore.collection("guard_accounts")
                    .document(accountDocId)
                    .set(data, SetOptions.merge())
            } catch (e: Exception) {
                Log.e(TAG, "saveGuardBankAccountToCloud error: ${e.message}")
            }
        }
    }

    /**
     * 💸 가드 주간 정산 입금 신청 (Firestore settlement_requests 저장 + 포함 오더 isSettled 원자적 마킹으로 중복 신청 원천 차단)
     */
    data class GuardSettlementRequest(
        val id: String = "",
        val guardName: String = "",
        val carPlate: String = "",
        val bankAccount: String = "",
        val grossAmount: Int = 0,
        val netAmount: Int = 0,
        val orderCount: Int = 0,
        val orderIds: List<String> = emptyList(),
        val status: String = "입금 대기",
        val requestedAt: Long = 0L
    )

    fun submitGuardSettlementRequest(
        guardName: String,
        carPlate: String,
        bankAccount: String,
        grossAmount: Int,
        netAmount: Int,
        orderCount: Int,
        orderIds: List<String> = emptyList(),
        onComplete: (Boolean, String) -> Unit
    ) {
        ensureFirebaseAuthSession {
            try {
                val trimmedAcc = bankAccount.trim()
                if (trimmedAcc.isBlank() || trimmedAcc.contains("미등록")) {
                    onComplete(false, "먼저 입금받을 정산 계좌번호를 등록해 주세요.")
                    return@ensureFirebaseAuthSession
                }
                if (netAmount <= 0 || orderCount <= 0) {
                    onComplete(false, "정산 신청할 완료된 미정산 운행 건이 없습니다.")
                    return@ensureFirebaseAuthSession
                }
                val now = System.currentTimeMillis()
                val reqId = "settle_$now"
                val safeOrderIds = orderIds.distinct().filter { it.isNotBlank() }.take(200)
                val payload = hashMapOf(
                    "id" to reqId,
                    "guardName" to guardName.trim().take(60),
                    "carPlate" to carPlate.trim().take(40),
                    "bankAccount" to trimmedAcc.take(120),
                    "grossAmount" to grossAmount.coerceAtLeast(0),
                    "netAmount" to netAmount.coerceAtLeast(0),
                    "orderCount" to orderCount,
                    "orderIds" to safeOrderIds,
                    "status" to "입금 대기",
                    "requestedAt" to now
                )
                val batch = firestore.batch()
                val reqRef = firestore.collection("settlement_requests").document(reqId)
                batch.set(reqRef, payload)
                // 포함된 오더들에 isSettled=true 마킹하여 중복 정산 신청 원천 차단
                safeOrderIds.forEach { orderId ->
                    val orderRef = firestore.collection(ORDERS_COLLECTION).document(orderId)
                    batch.set(
                        orderRef,
                        mapOf(
                            "isSettled" to true,
                            "settledRequestId" to reqId,
                            "updatedAt" to now
                        ),
                        SetOptions.merge()
                    )
                }
                batch.commit()
                    .addOnSuccessListener {
                        onComplete(true, "💸 주간 정산 입금 신청(${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(netAmount)}원 · ${orderCount}건)이 접수되었으며 중복 신청 방지가 적용되었습니다!")
                    }
                    .addOnFailureListener { e ->
                        Log.e(TAG, "submitGuardSettlementRequest error: ${e.message}")
                        onComplete(false, "정산 신청 저장 실패: ${e.localizedMessage ?: "네트워크/권한 오류"}")
                    }
            } catch (e: Exception) {
                onComplete(false, "정산 신청 오류: ${e.localizedMessage ?: "알 수 없는 오류"}")
            }
        }
    }

    fun listenToGuardSettlementRequests(
        guardName: String,
        onUpdated: (List<GuardSettlementRequest>) -> Unit
    ): ListenerRegistration? {
        return try {
            firestore.collection("settlement_requests")
                .whereEqualTo("guardName", guardName)
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) return@addSnapshotListener
                    val list = snapshot.documents.map { doc ->
                        GuardSettlementRequest(
                            id = doc.id,
                            guardName = doc.getString("guardName") ?: guardName,
                            carPlate = doc.getString("carPlate") ?: "",
                            bankAccount = doc.getString("bankAccount") ?: "",
                            grossAmount = (doc.getLong("grossAmount") ?: 0L).toInt(),
                            netAmount = (doc.getLong("netAmount") ?: 0L).toInt(),
                            orderCount = (doc.getLong("orderCount") ?: 0L).toInt(),
                            status = doc.getString("status") ?: "입금 대기",
                            requestedAt = doc.getLong("requestedAt") ?: 0L
                        )
                    }.sortedByDescending { it.requestedAt }
                    onUpdated(list)
                }
        } catch (e: Exception) {
            Log.e(TAG, "listenToGuardSettlementRequests error: ${e.message}")
            null
        }
    }

    /**
     * 🚨 가드 현장 응급 SOS 알림 클라우드 기록 (현재 GPS 포함)
     */
    fun sendGuardSosAlert(
        guardName: String,
        carPlate: String,
        lat: Double,
        lng: Double,
        reason: String,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        ensureFirebaseAuthSession {
            try {
                val alertId = "sos_${System.currentTimeMillis()}"
                val payload = hashMapOf(
                    "id" to alertId,
                    "guardName" to guardName.trim().take(60),
                    "carPlate" to carPlate.trim().take(40),
                    "lat" to lat,
                    "lng" to lng,
                    "reason" to reason.trim().take(300),
                    "status" to "긴급 접수",
                    "createdAt" to System.currentTimeMillis()
                )
                firestore.collection("guard_sos_alerts")
                    .document(alertId)
                    .set(payload)
                    .addOnSuccessListener { onComplete?.invoke(true) }
                    .addOnFailureListener { e ->
                        Log.e(TAG, "sendGuardSosAlert error: ${e.message}")
                        onComplete?.invoke(false)
                    }
            } catch (e: Exception) {
                Log.e(TAG, "sendGuardSosAlert exception: ${e.message}")
                onComplete?.invoke(false)
            }
        }
    }

    /**
     * 🔔 관리자 전용 FCM 푸시 알림 브로드캐스트 전송 (Firestore 저장 및 푸시 알림 발송)
     */
    fun sendFcmBroadcastNotification(
        context: Context,
        title: String,
        body: String,
        targetAudience: String = "전체 가입 회원",
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        try {
            val broadcastData = hashMapOf(
                "title" to title,
                "body" to body,
                "targetAudience" to targetAudience,
                "sentAt" to System.currentTimeMillis(),
                "status" to "전송 완료 (100%)"
            )
            firestore.collection("fcm_broadcasts")
                .add(broadcastData)
                .addOnSuccessListener {
                    BaldongFirebaseMessagingService.sendLocalNotification(context, title, body)
                    onComplete?.invoke(true)
                }
                .addOnFailureListener { err ->
                    logNonFatal("sendFcmBroadcastNotification", err)
                    onComplete?.invoke(false)
                }
        } catch (e: Exception) {
            logNonFatal("sendFcmBroadcastNotification", e)
            onComplete?.invoke(false)
        }
    }

    /**
     * 🔔 FCM 발송 이력 실시간 수신 리스너
     */
    fun listenToFcmBroadcastHistory(onHistoryUpdated: (List<Triple<String, String, String>>) -> Unit): ListenerRegistration? {
        return try {
            firestore.collection("fcm_broadcasts")
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) return@addSnapshotListener
                    val list = snapshot.documents.mapNotNull { doc ->
                        val title = doc.getString("title") ?: return@mapNotNull null
                        val body = doc.getString("body") ?: ""
                        val target = doc.getString("targetAudience") ?: "전체 회원"
                        Triple(title, body, target)
                    }
                    onHistoryUpdated(list)
                }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * 6. 1:1 안심톡 메시지 Firestore 전송
     */
    fun sendChatMessage(orderId: String, chatMessage: com.baldong.app.data.model.ChatMessage, onComplete: ((Boolean) -> Unit)? = null) {
        ensureFirebaseAuthSession {
            try {
                val senderUid = try {
                    com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid ?: ""
                } catch (_: Exception) { "" }
                val msgData = hashMapOf(
                    "id" to chatMessage.id,
                    "senderName" to chatMessage.senderName,
                    "senderUid" to senderUid,
                    "isDriver" to chatMessage.isDriver,
                    "messageText" to chatMessage.messageText,
                    "photoUri" to (chatMessage.photoUri ?: ""),
                    "timestamp" to chatMessage.timestamp,
                    "createdAt" to System.currentTimeMillis(),
                )

                firestore.collection(ORDERS_COLLECTION)
                    .document(orderId)
                    .collection("chats")
                    .document(chatMessage.id)
                    .set(msgData)
                    .addOnSuccessListener {
                        onComplete?.invoke(true)
                    }
                    .addOnFailureListener {
                        onComplete?.invoke(false)
                    }
            } catch (e: Exception) {
                Log.e(TAG, "sendChatMessage error: ${e.message}")
                onComplete?.invoke(false)
            }
        }
    }

    /**
     * 7. 1:1 안심톡 메시지 실시간 스냅샷 리스너
     */
    fun listenToChatMessages(
        orderId: String,
        onMessagesUpdated: (List<com.baldong.app.data.model.ChatMessage>) -> Unit,
    ): ListenerRegistration? {
        return try {
            firestore.collection(ORDERS_COLLECTION)
                .document(orderId)
                .collection("chats")
                .orderBy("createdAt")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "listenToChatMessages error: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        val messages = snapshot.documents.mapNotNull { doc ->
                            try {
                                com.baldong.app.data.model.ChatMessage(
                                    id = doc.getString("id") ?: doc.id,
                                    senderName = doc.getString("senderName") ?: "알 수 없음",
                                    isDriver = doc.getBoolean("isDriver") ?: false,
                                    messageText = doc.getString("messageText") ?: "",
                                    timestamp = doc.getString("timestamp") ?: "",
                                    photoUri = doc.getString("photoUri")?.ifBlank { null }
                                )
                            } catch (_: Exception) {
                                null
                            }
                        }
                        onMessagesUpdated(messages)
                    }
                }
        } catch (e: Exception) {
            Log.e(TAG, "listenToChatMessages failed: ${e.message}")
            null
        }
    }

    /**
     * 🔐 Firebase Auth 세션이 비어 있을 때(로그아웃 직후·앱 콜드 스타트 직후 등) 익명 세션을 보장한 뒤 콜백 실행
     */
    fun ensureFirebaseAuthSession(onReady: () -> Unit) {
        try {
            val auth = com.google.firebase.auth.FirebaseAuth.getInstance()
            if (auth.currentUser != null) {
                onReady()
            } else {
                auth.signInAnonymously()
                    .addOnCompleteListener { onReady() }
            }
        } catch (_: Exception) {
            onReady()
        }
    }

    /**
     * 8. 회원 정보(구글/카카오/휴대폰 인증) Cloud Firestore users 컬렉션 동기화
     */
    fun syncUserProfileToCloud(
        userId: String,
        name: String,
        phone: String,
        email: String = "",
        provider: String = "",
        address: String = "",
        detailAddress: String = "",
        points: Int = -1,
        petSummary: String? = null,
        profileImageUrl: String? = null,
        ownerRealName: String = "",
        syncAddressFields: Boolean = false,
        referralCode: String = "",
        updatedAt: Long = System.currentTimeMillis(),
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        val targetId = userId.ifBlank { email.ifBlank { phone } }.trim()
        if (targetId.isBlank()) {
            onComplete?.invoke(false)
            return
        }
        ensureFirebaseAuthSession {
            try {
                val authUid = try {
                    com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid ?: ""
                } catch (_: Exception) { "" }
                val trimmedRealName = ownerRealName.trim().takeUnless { it == "홍길동" }.orEmpty()
                val trimmedName = name.trim().takeUnless { it == "홍길동" }.orEmpty()
                val resolvedName = trimmedRealName.ifBlank { trimmedName }
                val trimmedAddress = address.trim()
                val trimmedDetail = detailAddress.trim()
                val nowTs = if (updatedAt > 0L) updatedAt else System.currentTimeMillis()

                val userMap = hashMapOf<String, Any>(
                    "userId" to targetId,
                    "role" to "USER",
                    "authUid" to authUid,
                    "lastLoginAt" to nowTs,
                    "updatedAt" to nowTs
                )
                if (authUid.isNotBlank()) {
                    userMap["ownerAuthUid"] = authUid
                }
                if (resolvedName.isNotBlank()) {
                    userMap["name"] = resolvedName
                    userMap["ownerRealName"] = resolvedName
                }
                if (phone.isNotBlank()) userMap["phone"] = phone.trim()
                if (email.isNotBlank()) userMap["email"] = email.trim()
                if (provider.isNotBlank()) userMap["provider"] = provider.trim()
                if (referralCode.isNotBlank()) userMap["referralCode"] = referralCode.trim()
                if (syncAddressFields || trimmedAddress.isNotBlank()) {
                    userMap["address"] = trimmedAddress
                }
                if (syncAddressFields || trimmedDetail.isNotBlank()) {
                    userMap["detailAddress"] = trimmedDetail
                }
                if (syncAddressFields || trimmedAddress.isNotBlank() || trimmedDetail.isNotBlank()) {
                    userMap["fullAddress"] = "$trimmedAddress $trimmedDetail".trim()
                }
                if (points >= 0) {
                    userMap["points"] = points
                    userMap["points_ts"] = nowTs
                }
                if (!petSummary.isNullOrBlank()) {
                    userMap["pet"] = petSummary
                    userMap["petSummary"] = petSummary
                }
                if (!profileImageUrl.isNullOrBlank()) {
                    userMap["profileImageUrl"] = profileImageUrl
                    userMap["photoUrl"] = profileImageUrl
                }

                val docRef = firestore.collection(USERS_COLLECTION).document(targetId)
                docRef.get().addOnSuccessListener { doc ->
                    if (!doc.exists()) {
                        userMap["createdAt"] = System.currentTimeMillis()
                        if (!userMap.containsKey("provider")) {
                            userMap["provider"] = "일반"
                        }
                        if (points < 0) {
                            userMap["points"] = 1000
                        }
                    } else if (points < 0 && !doc.contains("points")) {
                        userMap["points"] = 1000
                    }
                    docRef.set(userMap, SetOptions.merge())
                        .addOnSuccessListener {
                            Log.d(TAG, "User profile successfully synced to Firestore: $targetId ($name)")
                            onComplete?.invoke(true)
                        }
                        .addOnFailureListener { e ->
                            Log.e(TAG, "Failed to sync user profile: ${e.message}")
                            onComplete?.invoke(false)
                        }
                }.addOnFailureListener {
                    // 일시적 조회 실패 시 기존 회원의 포인트를 1,000P로 덮어쓰지 않도록 points 미지정 시 제외
                    if (!userMap.containsKey("provider")) {
                        userMap["provider"] = "일반"
                    }
                    docRef.set(userMap, SetOptions.merge())
                        .addOnCompleteListener { onComplete?.invoke(it.isSuccessful) }
                }
            } catch (e: Exception) {
                Log.e(TAG, "syncUserProfileToCloud error: ${e.message}")
                onComplete?.invoke(false)
            }
        }
    }

    /**
     * 8-1. Cloud Firestore users 컬렉션에서 회원 존재 여부 확인 (탈퇴 여부 및 미가입 검증)
     */
    fun checkUserExistsInCloud(
        userId: String,
        email: String = "",
        phone: String = "",
        onError: ((String) -> Unit)? = null,
        onResult: (exists: Boolean, userData: Map<String, Any>?) -> Unit
    ) {
        val validUserId = userId.trim()
        val validEmail = email.trim()
        val validPhone = phone.trim()

        if (validUserId.isBlank() && validEmail.isBlank() && validPhone.isBlank()) {
            onResult(false, null)
            return
        }

        ensureFirebaseAuthSession {
            try {
                val targetDocId = if (validUserId.isNotBlank()) validUserId else validEmail
                firestore.collection(USERS_COLLECTION).document(targetDocId).get()
                    .addOnSuccessListener { doc ->
                        if (doc.exists() && doc.data != null) {
                            onResult(true, doc.data)
                        } else if (validEmail.isNotBlank() && validEmail != targetDocId) {
                            firestore.collection(USERS_COLLECTION).document(validEmail).get()
                                .addOnSuccessListener { emailDoc ->
                                    if (emailDoc.exists() && emailDoc.data != null) {
                                        onResult(true, emailDoc.data)
                                    } else {
                                        checkByFieldQuery(validEmail, validPhone, onError, onResult)
                                    }
                                }
                                .addOnFailureListener { err ->
                                    Log.w(TAG, "checkUserExistsInCloud emailDoc error: ${err.message}")
                                    checkByFieldQuery(validEmail, validPhone, onError, onResult)
                                }
                        } else {
                            checkByFieldQuery(validEmail, validPhone, onError, onResult)
                        }
                    }
                    .addOnFailureListener { err ->
                        Log.w(TAG, "checkUserExistsInCloud doc error: ${err.message}")
                        checkByFieldQuery(validEmail, validPhone, onError, onResult)
                    }
            } catch (e: Exception) {
                Log.e(TAG, "checkUserExistsInCloud error: ${e.message}")
                if (onError != null) {
                    onError(e.localizedMessage ?: "서버 연결 오류")
                } else {
                    onResult(false, null)
                }
            }
        }
    }

    private fun checkByFieldQuery(
        email: String,
        phone: String,
        onError: ((String) -> Unit)? = null,
        onResult: (exists: Boolean, userData: Map<String, Any>?) -> Unit
    ) {
        if (email.isNotBlank()) {
            firestore.collection(USERS_COLLECTION)
                .whereEqualTo("email", email)
                .limit(1)
                .get()
                .addOnSuccessListener { qs ->
                    if (!qs.isEmpty && qs.documents[0].data != null) {
                        onResult(true, qs.documents[0].data)
                    } else if (phone.isNotBlank()) {
                        firestore.collection(USERS_COLLECTION)
                            .whereEqualTo("phone", phone)
                            .limit(1)
                            .get()
                            .addOnSuccessListener { pqs ->
                                if (!pqs.isEmpty && pqs.documents[0].data != null) {
                                    onResult(true, pqs.documents[0].data)
                                } else {
                                    onResult(false, null)
                                }
                            }
                            .addOnFailureListener { err ->
                                Log.w(TAG, "checkByFieldQuery phone error: ${err.message}")
                                if (onError != null) onError(err.localizedMessage ?: "서버 조회 실패") else onResult(false, null)
                            }
                    } else {
                        onResult(false, null)
                    }
                }
                .addOnFailureListener { err ->
                    Log.w(TAG, "checkByFieldQuery email error: ${err.message}")
                    if (onError != null) onError(err.localizedMessage ?: "서버 조회 실패") else onResult(false, null)
                }
        } else if (phone.isNotBlank()) {
            firestore.collection(USERS_COLLECTION)
                .whereEqualTo("phone", phone)
                .limit(1)
                .get()
                .addOnSuccessListener { pqs ->
                    if (!pqs.isEmpty && pqs.documents[0].data != null) {
                        onResult(true, pqs.documents[0].data)
                    } else {
                        onResult(false, null)
                    }
                }
                .addOnFailureListener { err ->
                    Log.w(TAG, "checkByFieldQuery phone-only error: ${err.message}")
                    if (onError != null) onError(err.localizedMessage ?: "서버 조회 실패") else onResult(false, null)
                }
        } else {
            onResult(false, null)
        }
    }

    /**
     * 8-2. 회원 탈퇴 시 Cloud Firestore users 컬렉션에서 해당 회원 문서 영구 삭제
     */
    fun deleteUserProfileFromCloud(
        userId: String,
        email: String = "",
        phone: String = "",
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        ensureFirebaseAuthSession {
            try {
                val tasks = mutableListOf<Task<*>>()
                val currentAuthUid = try {
                    com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid ?: ""
                } catch (_: Exception) { "" }

                // 앱 재설치·카카오 익명 UID 변경 직후에도 본인 users 문서 삭제가 보안 규칙(ownerAuthUid)을 통과하도록 소유권 동기화 후 삭제
                fun claimAndDeleteUserDoc(ref: com.google.firebase.firestore.DocumentReference): Task<*> {
                    return if (currentAuthUid.isNotBlank()) {
                        ref.set(mapOf("ownerAuthUid" to currentAuthUid), SetOptions.merge())
                            .continueWithTask { ref.delete() }
                    } else {
                        ref.delete()
                    }
                }

                val docIds = listOf(userId, email, phone).map { it.trim() }.filter { it.isNotBlank() }.distinct()
                docIds.forEach { id ->
                    tasks.add(claimAndDeleteUserDoc(firestore.collection(USERS_COLLECTION).document(id)))
                }

                fun deleteUserQueryResults(queryTask: Task<com.google.firebase.firestore.QuerySnapshot>): Task<*> {
                    return queryTask.continueWithTask { t ->
                        if (!t.isSuccessful || t.result == null) {
                            Tasks.forResult(null)
                        } else {
                            val delTasks = t.result.documents.map { claimAndDeleteUserDoc(it.reference) }
                            if (delTasks.isEmpty()) Tasks.forResult(null) else Tasks.whenAllComplete(delTasks)
                        }
                    }
                }

                // orders 컬렉션은 보안 규칙상 일반 회원 delete 금지(전자상거래법 거래기록 보관) -> 모든 개인정보 필드 익명화·영구 파기
                val now = System.currentTimeMillis()
                val orderPiiPurgePayload = hashMapOf<String, Any>(
                    "ownerName" to "탈퇴회원",
                    "ownerPhone" to "",
                    "userEmail" to "",
                    "pickupAddress" to "(회원탈퇴 파기)",
                    "encryptedDoorlock" to FieldValue.delete(),
                    "doorlockPassword" to FieldValue.delete(),
                    "doorlockPhotoUri" to FieldValue.delete(),
                    "doorlockPurged" to true,
                    "userWithdrawn" to true,
                    "updatedAt" to now
                )
                fun anonymizeOrderQueryResults(queryTask: Task<com.google.firebase.firestore.QuerySnapshot>): Task<*> {
                    return queryTask.continueWithTask { t ->
                        if (!t.isSuccessful || t.result == null) {
                            Tasks.forResult(null)
                        } else {
                            val updateTasks = t.result.documents.map {
                                it.reference.set(orderPiiPurgePayload, SetOptions.merge())
                            }
                            if (updateTasks.isEmpty()) Tasks.forResult(null) else Tasks.whenAllComplete(updateTasks)
                        }
                    }
                }

                // 1. users 컬렉션에서 userId, email, phone 일치 문서 전수 삭제 (보안 규칙 limit<=10 준수)
                if (userId.isNotBlank()) {
                    tasks.add(deleteUserQueryResults(firestore.collection(USERS_COLLECTION).whereEqualTo("userId", userId.trim()).limit(10).get()))
                }
                if (phone.isNotBlank()) {
                    tasks.add(deleteUserQueryResults(firestore.collection(USERS_COLLECTION).whereEqualTo("phone", phone.trim()).limit(10).get()))
                }
                if (email.isNotBlank()) {
                    tasks.add(deleteUserQueryResults(firestore.collection(USERS_COLLECTION).whereEqualTo("email", email.trim()).limit(10).get()))
                }

                // 2. orders 컬렉션에서도 탈퇴 회원의 모든 개인정보(성함·전화·주소·이메일·도어락) 즉시 익명화·파기
                if (userId.isNotBlank()) {
                    tasks.add(anonymizeOrderQueryResults(firestore.collection(ORDERS_COLLECTION).whereEqualTo("userId", userId.trim()).get()))
                }
                if (email.isNotBlank()) {
                    tasks.add(anonymizeOrderQueryResults(firestore.collection(ORDERS_COLLECTION).whereEqualTo("userEmail", email.trim()).get()))
                }
                if (phone.isNotBlank()) {
                    tasks.add(anonymizeOrderQueryResults(firestore.collection(ORDERS_COLLECTION).whereEqualTo("ownerPhone", phone.trim()).get()))
                }

                if (tasks.isEmpty()) {
                    onComplete?.invoke(true)
                } else {
                    Tasks.whenAllComplete(tasks)
                        .addOnCompleteListener {
                            Log.d(TAG, "deleteUserProfileFromCloud completed (${tasks.size} tasks)")
                            onComplete?.invoke(true)
                        }
                }
            } catch (e: Exception) {
                Log.e(TAG, "deleteUserProfileFromCloud error: ${e.message}")
                onComplete?.invoke(false)
            }
        }
    }

    /**
     * 9. Cloud Firestore 전체 가입 회원 목록 실시간 동기화 리스너 (관리자 대시보드 연동)
     */
    fun listenToCloudUsers(onUsersUpdated: (List<Triple<String, String, String>>) -> Unit): ListenerRegistration? {
        return try {
            firestore.collection(USERS_COLLECTION)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "listenToCloudUsers error: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        val list = snapshot.documents.mapNotNull { doc ->
                            try {
                                val name = doc.getString("name") ?: "발자국보호자"
                                val phone = doc.getString("phone") ?: ""
                                val email = doc.getString("email") ?: ""
                                val provider = doc.getString("provider") ?: "일반"
                                val points = (doc.get("points") as? Number)?.toInt() ?: doc.getString("points")?.toIntOrNull() ?: 0
                                val providerIcon = when (provider) {
                                    "Google" -> "🔴 Google"
                                    "Kakao" -> "💛 카카오톡"
                                    else -> "🔐 일반"
                                }
                                val formattedPoints = java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(points)
                                val detail = "$providerIcon 계정${if (email.isNotBlank()) " ($email)" else ""} | ${formattedPoints}P"
                                Triple(name, if (phone.isNotBlank()) phone else "연락처 미등록", detail)
                            } catch (_: Exception) {
                                null
                            }
                        }
                        onUsersUpdated(list)
                    }
                }
        } catch (e: Exception) {
            Log.e(TAG, "listenToCloudUsers error: ${e.message}")
            null
        }
    }

    /**
     * 👑 관리자 전용 구조화 회원 모델 (실제 Firestore 문서 ID 보존 — 유령 문서 생성 방지)
     */
    data class AdminCloudUser(
        val docId: String,
        val name: String,
        val phone: String,
        val email: String,
        val provider: String,
        val petSummary: String,
        val points: Int
    )

    fun listenToCloudUsersDetailed(
        onUsersUpdated: (List<AdminCloudUser>) -> Unit,
        onError: ((String) -> Unit)? = null
    ): ListenerRegistration? {
        return try {
            firestore.collection(USERS_COLLECTION)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "listenToCloudUsersDetailed error: ${error.message}")
                        onError?.invoke(error.message ?: "회원 목록 로드 실패")
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        val list = snapshot.documents.mapNotNull { doc ->
                            try {
                                AdminCloudUser(
                                    docId = doc.id,
                                    name = doc.getString("name")?.ifBlank { "발자국보호자" } ?: "발자국보호자",
                                    phone = doc.getString("phone")?.ifBlank { "연락처 미등록" } ?: "연락처 미등록",
                                    email = doc.getString("email").orEmpty(),
                                    provider = doc.getString("provider")?.ifBlank { "일반" } ?: "일반",
                                    petSummary = doc.getString("pet")?.ifBlank { null }
                                        ?: doc.getString("petSummary")?.ifBlank { null }
                                        ?: "미등록",
                                    points = (doc.get("points") as? Number)?.toInt()
                                        ?: doc.getString("points")?.toIntOrNull()
                                        ?: 0
                                )
                            } catch (_: Exception) {
                                null
                            }
                        }.sortedByDescending { it.points }
                        onUsersUpdated(list)
                    }
                }
        } catch (e: Exception) {
            logNonFatal("listenToCloudUsersDetailed", e)
            onError?.invoke(e.message ?: "회원 목록 리스너 오류")
            null
        }
    }

    /**
     * 💳 관리자 전용 예약 정산 완료 / 100% 환불 취소 실반영 (PG cancelPgPayment 연동 + Firestore 상태 갱신 + 도어락 파기 + 사용 포인트 자동 환원)
     */
    fun adminSettleOrRefundOrder(
        order: BookingItem,
        isRefund: Boolean,
        onComplete: ((Boolean, String) -> Unit)? = null
    ) {
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        fun finishOnMain(ok: Boolean, msg: String) {
            mainHandler.post { onComplete?.invoke(ok, msg) }
        }
        try {
            val docRef = firestore.collection(ORDERS_COLLECTION).document(order.id)
            docRef.get().addOnSuccessListener { existingSnap ->
                val existingDispatch = existingSnap?.getString("dispatchStatus") ?: order.dispatchStatus
                val existingStatus = existingSnap?.getString("status") ?: order.status
                val alreadyRefundedOrCancelled =
                    existingDispatch.equals("REFUNDED", ignoreCase = true) ||
                        existingDispatch.equals("CANCELLED", ignoreCase = true) ||
                        existingStatus.contains("환불") ||
                        existingStatus.contains("취소") ||
                        (existingSnap?.getBoolean("pointsRefunded") == true)

                if (isRefund && alreadyRefundedOrCancelled) {
                    finishOnMain(false, "이미 환불 또는 취소 처리된 주문입니다. (중복 포인트 환원 차단)")
                    return@addOnSuccessListener
                }

                val pgKeysToCancel = mutableListOf<String>()
                if (isRefund) {
                    val mainKey = existingSnap?.getString("paymentKey")?.trim().orEmpty()
                    if (mainKey.isNotBlank() && !mainKey.startsWith("point_full_")) {
                        pgKeysToCancel.add(mainKey)
                    }
                    val extraPaid = existingSnap?.getBoolean("extraFeePaid") ?: order.extraFeePaid
                    val extraKey = (existingSnap?.getString("extraFeePaymentKey") ?: order.extraFeePaymentKey).trim()
                    if (extraPaid && extraKey.isNotBlank() && !extraKey.startsWith("point_full_") && extraKey !in pgKeysToCancel) {
                        pgKeysToCancel.add(extraKey)
                    }
                }

                fun applyFirestoreUpdate(pgCancelledAny: Boolean) {
                    val newStatus = if (isRefund) "💳 관리자 환불/가결제 취소 완료" else "✅ 관리자 최종 정산 완료"
                    val newDispatch = if (isRefund) "REFUNDED" else "SETTLED"
                    val now = System.currentTimeMillis()
                    val updateMap = hashMapOf<String, Any>(
                        "status" to newStatus,
                        "isCompleted" to true,
                        "dispatchStatus" to newDispatch,
                        "encryptedDoorlock" to com.google.firebase.firestore.FieldValue.delete(),
                        "doorlockPassword" to com.google.firebase.firestore.FieldValue.delete(),
                        "doorlockPurged" to true,
                        "bodycamLiveUrl" to "",
                        "bodycamLiveActive" to false,
                        "updatedAt" to now
                    )
                    if (isRefund) {
                        updateMap["pointsRefunded"] = true
                    }

                    docRef.set(updateMap, SetOptions.merge())
                        .addOnSuccessListener {
                            syncPublicTrackingSnapshot(
                                booking = order.copy(
                                    status = newStatus,
                                    dispatchStatus = newDispatch,
                                    isCompleted = true
                                ),
                                preserveExistingOwner = true
                            )
                            val refundPts = if (isRefund) {
                                com.baldong.app.domain.BookingPricingEngine.calculateRefundPoints(
                                    order.usedPoints,
                                    order.symptomNote
                                )
                            } else 0
                            val pgPrefix = if (pgCancelledAny) "💳 PG 결제 취소 + " else "💳 "

                            val targetUserDoc = order.userId.ifBlank { order.userEmail }
                            if (isRefund && refundPts > 0 && targetUserDoc.isNotBlank()) {
                                adminAdjustUserPointsInCloud(
                                    targetDocId = targetUserDoc,
                                    deltaPoints = refundPts,
                                    reasonTitle = "🔄 [관리자 환불 취소] ${order.petName} 예약 사용 포인트 환원"
                                ) { ptOk, newPts ->
                                    val msg = if (ptOk) {
                                        "${pgPrefix}환불 완료 + 사용 포인트 ${refundPts}P 자동 환원 (회원 보유: ${newPts}P)"
                                    } else {
                                        "${pgPrefix}주문 환불 상태는 반영되었습니다. (포인트 수동 확인 필요)"
                                    }
                                    finishOnMain(true, msg)
                                }
                            } else {
                                finishOnMain(
                                    true,
                                    if (isRefund) "${pgPrefix}환불 취소 및 도어락 파기가 서버에 반영되었습니다."
                                    else "✅ 최종 정산 완료 및 도어락 파기가 서버에 반영되었습니다."
                                )
                            }
                        }
                        .addOnFailureListener { err ->
                            logNonFatal("adminSettleOrRefundOrder", err)
                            finishOnMain(false, "서버 반영 실패: ${err.message}")
                        }
                }

                if (pgKeysToCancel.isNotEmpty()) {
                    backgroundSyncExecutor.execute {
                        var anyPgCancelled = false
                        for (key in pgKeysToCancel) {
                            val res = kotlinx.coroutines.runBlocking {
                                BaldongCloudFunctionsClient.cancelPgPayment(
                                    orderId = order.id,
                                    paymentKey = key,
                                    cancelReason = "관리자 환불 취소"
                                )
                            }
                            if (!res.ok) {
                                finishOnMain(false, "PG 환불 취소 실패: ${res.errorMessage.ifBlank { "서버 응답 오류" }}")
                                return@execute
                            }
                            if (res.result?.optBoolean("pgCancelled") == true) {
                                anyPgCancelled = true
                            }
                        }
                        applyFirestoreUpdate(anyPgCancelled)
                    }
                } else {
                    applyFirestoreUpdate(false)
                }
            }.addOnFailureListener { err ->
                logNonFatal("adminSettleOrRefundOrder.get", err)
                finishOnMain(false, "주문 상태 확인 실패: ${err.message}")
            }
        } catch (e: Exception) {
            logNonFatal("adminSettleOrRefundOrder", e)
            finishOnMain(false, "처리 중 오류: ${e.message}")
        }
    }

    /**
     * 5. 앱 필수/권장 버전 실시간 감지 (강제·권장 업데이트 + APK/스토어 다운로드 URL 지원)
     */
    fun listenToAppVersionConfig(
        onUpdateRequired: (
            minVersionCode: Long,
            latestVersionCode: Long,
            latestVersionName: String,
            updateMessage: String,
            androidUpdateUrl: String
        ) -> Unit
    ): ListenerRegistration? {
        return try {
            firestore.collection("app_config")
                .document("version_control")
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null || !snapshot.exists()) {
                        return@addSnapshotListener
                    }
                    val minVersionCode = snapshot.getLong("minVersionCode") ?: 1L
                    val latestVersionCode = snapshot.getLong("latestVersionCode") ?: minVersionCode
                    val latestVersionName = snapshot.getString("latestVersionName") ?: "최신버전"
                    val updateMessage = snapshot.getString("updateMessage")
                        ?: "안정적인 서비스 이용과 보안 강화를 위해 최신 버전 업데이트가 필요합니다."
                    val androidUpdateUrl = snapshot.getString("androidUpdateUrl").orEmpty().trim()

                    onUpdateRequired(
                        minVersionCode,
                        latestVersionCode,
                        latestVersionName,
                        updateMessage,
                        androidUpdateUrl
                    )
                }
        } catch (e: Exception) {
            Log.e(TAG, "listenToAppVersionConfig error: ${e.message}")
            null
        }
    }

    /**
     * 기본 버전 설정 초기 생성/보장 (관리자 계정으로 로그인된 세션에서만 쓰기 수행 — firestore.rules isAdmin() 준수)
     */
    fun initDefaultVersionConfigIfMissing(currentVersionCode: Long, currentVersionName: String) {
        try {
            val currentUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser ?: return
            val email = currentUser.email?.lowercase(java.util.Locale.ROOT).orEmpty()
            val isVerifiedAdminEmail = currentUser.isEmailVerified &&
                (email == "g70334098@gmail.com" || email == "seonha2525@gmail.com")
            if (!isVerifiedAdminEmail) return

            val docRef = firestore.collection("app_config").document("version_control")
            docRef.get().addOnSuccessListener { doc ->
                val existingCode = if (doc.exists()) (doc.getLong("minVersionCode") ?: 0L) else 0L
                if (!doc.exists() || existingCode < currentVersionCode) {
                    val initialConfig = hashMapOf(
                        "minVersionCode" to currentVersionCode,
                        "latestVersionCode" to currentVersionCode,
                        "latestVersionName" to currentVersionName,
                        "androidUpdateUrl" to "https://baldong.com/발자국동행_앱_설치파일.apk?v=$currentVersionCode",
                        "updateMessage" to "안정적인 서비스 이용과 보안 강화를 위해 최신 버전 업데이트가 필요합니다.",
                        "updatedAt" to System.currentTimeMillis()
                    )
                    docRef.set(initialConfig, SetOptions.merge())
                }
            }
        } catch (_: Exception) {}
    }

    /**
     * 10. 다중 반려동물, 복약 알리미, 예방접종, 의료 가계부, 보유 쿠폰 데이터를 Firestore users/{userId} 문서에 실시간 백업
     */
    fun syncUserExtendedDataToCloud(userId: String, fieldKey: String, jsonValue: String, timestamp: Long = System.currentTimeMillis()) {
        if (userId.isBlank()) return
        ensureFirebaseAuthSession {
            try {
                val updateMap = hashMapOf<String, Any>(
                    fieldKey to jsonValue,
                    "${fieldKey}_ts" to timestamp,
                    "updatedAt" to timestamp
                )
                firestore.collection(USERS_COLLECTION)
                    .document(userId.trim())
                    .set(updateMap, SetOptions.merge())
            } catch (e: Exception) {
                Log.e(TAG, "syncUserExtendedDataToCloud error: ${e.message}")
            }
        }
    }

    /**
     * 10-1. 앱 실행/로그인 시 Firestore users/{userId} 문서에 백업된 다중 반려동물·복약·접종·가계부·쿠폰 데이터를 로컬로 자동 복원
     */
    fun restoreUserExtendedDataFromCloud(
        context: Context,
        userId: String,
        onRestored: (() -> Unit)? = null
    ) {
        if (userId.isBlank()) return
        ensureFirebaseAuthSession {
            try {
                firestore.collection(USERS_COLLECTION)
                    .document(userId.trim())
                    .get()
                .addOnSuccessListener { doc ->
                    if (doc != null && doc.exists()) {
                        val prefs = context.getSharedPreferences("BaljagukAppDiskPrefs", Context.MODE_PRIVATE)
                        val editor = prefs.edit()
                        var changed = false
                        val sanitized = userId.trim().replace("[^a-zA-Z0-9_]".toRegex(), "_")
                        val cloudPoints = (doc.get("points") as? Number)?.toInt() ?: doc.getString("points")?.toIntOrNull()
                        val cloudPointsTs = doc.getLong("points_ts") ?: 0L
                        val localPointsTs = prefs.getLong("user_points_${sanitized}_ts", 0L)
                        if (cloudPoints != null && (localPointsTs == 0L || cloudPointsTs > localPointsTs)) {
                            val finalPoints = cloudPoints.coerceAtLeast(0)
                            editor.putInt("user_points", finalPoints)
                            if (sanitized.isNotBlank()) {
                                editor.putInt("user_points_$sanitized", finalPoints)
                                if (cloudPointsTs > 0L) {
                                    editor.putLong("user_points_${sanitized}_ts", cloudPointsTs)
                                }
                            }
                            changed = true
                        } else if (localPointsTs > 0L && localPointsTs > cloudPointsTs) {
                            // 로컬 포인트(예: 출석 룰렛 적립 등)가 클라우드보다 최신이면 클라우드로 재동기화
                            val localPts = prefs.getInt(
                                if (sanitized.isNotBlank()) "user_points_$sanitized" else "user_points",
                                1000
                            )
                            syncUserPointsAtomicallyToCloud(context, userId, localPts, localPointsTs)
                        }
                        val cloudUpdatedAt = (doc.get("updatedAt") as? Number)?.toLong() ?: 0L
                        val localProfileTs = prefs.getLong("user_profile_updated_ts", 0L)
                        val isCloudProfileNewer = localProfileTs == 0L || cloudUpdatedAt > localProfileTs

                        val cloudProfileImg = doc.getString("profileImageUrl") ?: doc.getString("photoUrl") ?: doc.getString("profile_image")
                        if (!cloudProfileImg.isNullOrBlank()) {
                            editor.putString("user_profile_image", cloudProfileImg)
                            changed = true
                        }
                        val localRealName = prefs.getString("owner_real_name", "")?.trim().orEmpty()
                        val localNickname = prefs.getString("user_nickname", "")?.trim().orEmpty()
                        val isLocalNamePlaceholder = localRealName.isBlank() || localRealName == "홍길동" || localRealName == "발자국동행보호자" || localRealName == "보호자"
                        val cloudRealName = (doc.getString("ownerRealName") ?: doc.getString("name"))?.trim()
                        if (!cloudRealName.isNullOrBlank() && cloudRealName != "홍길동" && (isLocalNamePlaceholder || isCloudProfileNewer)) {
                            editor.putString("owner_real_name", cloudRealName)
                            editor.putString("user_nickname", cloudRealName)
                            changed = true
                        } else if (localRealName == "홍길동" || localNickname == "홍길동") {
                            if (localRealName == "홍길동") editor.remove("owner_real_name")
                            if (localNickname == "홍길동") editor.remove("user_nickname")
                            changed = true
                        }
                        val localPhone = prefs.getString("user_phone", "")?.trim().orEmpty()
                        val cloudPhone = doc.getString("phone")?.trim()
                        if (!cloudPhone.isNullOrBlank() && (localPhone.isBlank() || isCloudProfileNewer)) {
                            editor.putString("user_phone", cloudPhone)
                            changed = true
                        }
                        val localAddress = prefs.getString("user_address", "")?.trim().orEmpty()
                        val cloudAddress = doc.getString("address")?.trim()
                        if (!cloudAddress.isNullOrBlank() && (localAddress.isBlank() || isCloudProfileNewer)) {
                            editor.putString("user_address", cloudAddress)
                            changed = true
                        }
                        val localDetailAddress = prefs.getString("user_detail_address", "")?.trim().orEmpty()
                        val cloudDetailAddress = doc.getString("detailAddress")?.trim()
                        if (cloudDetailAddress != null && ((cloudDetailAddress.isNotBlank() && localDetailAddress.isBlank()) || (isCloudProfileNewer && (cloudDetailAddress.isNotBlank() || !cloudAddress.isNullOrBlank())))) {
                            editor.putString("user_detail_address", cloudDetailAddress)
                            changed = true
                        }
                        if (isCloudProfileNewer && cloudUpdatedAt > 0L) {
                            editor.putLong("user_profile_updated_ts", cloudUpdatedAt)
                        } else if (localProfileTs > 0L && localProfileTs > cloudUpdatedAt) {
                            // 로컬에서 방금 수정한 프로필(보호자 실명/연락처/주소)이 클라우드보다 최신이면 클라우드로 재동기화
                            val pushName = localRealName.takeUnless { it.isBlank() || it == "홍길동" }
                                ?: localNickname.takeUnless { it.isBlank() || it == "홍길동" }
                                ?: ""
                            if (pushName.isNotBlank() || localPhone.isNotBlank() || localAddress.isNotBlank()) {
                                syncUserProfileToCloud(
                                    userId = userId,
                                    name = pushName,
                                    ownerRealName = pushName,
                                    phone = localPhone,
                                    address = localAddress,
                                    detailAddress = localDetailAddress,
                                    points = -1,
                                    syncAddressFields = localAddress.isNotBlank() || localDetailAddress.isNotBlank(),
                                    updatedAt = localProfileTs
                                )
                            }
                        }
                        listOf(
                            "multi_pet_list_json",
                            "medication_list_json",
                            "vaccine_list_json",
                            "pet_expense_list_json",
                            "coupon_list_json",
                            "point_logs_json"
                        ).forEach { key ->
                            val cloudVal = doc.getString(key)
                            val cloudTs = doc.getLong("${key}_ts") ?: 0L
                            val targetLocalKey = if (key == "point_logs_json" && sanitized.isNotBlank()) "point_logs_json_$sanitized" else key
                            val localVal = prefs.getString(targetLocalKey, null)
                            val localTs = prefs.getLong("${targetLocalKey}_ts", 0L)
                            if (cloudVal != null && (localVal == null || cloudTs > localTs)) {
                                var finalVal = cloudVal
                                if (key == "multi_pet_list_json" && !localVal.isNullOrBlank()) {
                                    // 클라우드 백업 시 용량 제한으로 사진이 제외된 경우 로컬 반려동물 사진 보존
                                    try {
                                        val localArr = org.json.JSONArray(localVal)
                                        val localPhotos = HashMap<String, String>()
                                        for (i in 0 until localArr.length()) {
                                            val lo = localArr.getJSONObject(i)
                                            val lid = lo.optString("id")
                                            val limg = lo.optString("imageUriStr").ifEmpty { lo.optString("photoDataUri") }
                                            if (lid.isNotBlank() && limg.isNotBlank()) localPhotos[lid] = limg
                                        }
                                        if (localPhotos.isNotEmpty()) {
                                            val cloudArr = org.json.JSONArray(cloudVal)
                                            for (i in 0 until cloudArr.length()) {
                                                val co = cloudArr.getJSONObject(i)
                                                val cid = co.optString("id")
                                                val cimg = co.optString("imageUriStr").ifEmpty { co.optString("photoDataUri") }
                                                if (cimg.isBlank() && localPhotos.containsKey(cid)) {
                                                    co.put("imageUriStr", localPhotos[cid])
                                                    co.put("photoDataUri", localPhotos[cid])
                                                }
                                            }
                                            finalVal = cloudArr.toString()
                                        }
                                    } catch (_: Exception) {}
                                }
                                editor.putString(targetLocalKey, finalVal)
                                if (cloudTs > 0L) {
                                    editor.putLong("${targetLocalKey}_ts", cloudTs)
                                }
                                changed = true
                            }
                        }
                        if (sanitized.isNotBlank() && doc.getString("playstore_review_claimed") == "true") {
                            if (!prefs.getBoolean("event_playstore_claimed_$sanitized", false)) {
                                editor.putBoolean("event_playstore_claimed_$sanitized", true)
                                changed = true
                            }
                        }
                        if (changed) {
                            editor.apply()
                            onRestored?.invoke()
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "restoreUserExtendedDataFromCloud error: ${e.message}")
            }
        }
    }

    /**
     * 11. 네이버 블로그 / 유튜브 포스팅 10,000P 이벤트 검수 신청 Firestore 저장
     */
    fun submitBlogYoutubeEventToCloud(
        userId: String,
        userName: String,
        userPhone: String,
        postUrl: String,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        ensureFirebaseAuthSession {
            try {
                val cleanId = userId.ifBlank { userPhone }.trim().replace("[^a-zA-Z0-9_@.-]".toRegex(), "_")
                val docId = if (cleanId.isNotBlank()) "blog_${cleanId}_${System.currentTimeMillis()}" else "blog_${System.currentTimeMillis()}"
                val safeUrl = postUrl.trim().take(500)
                val data = hashMapOf<String, Any>(
                    "id" to docId,
                    "type" to "BLOG_YOUTUBE",
                    "category" to "📝 네이버 블로그 / 유튜브 포스팅",
                    "userId" to userId.ifBlank { userPhone },
                    "userName" to userName.trim().take(60),
                    "userPhone" to userPhone.trim().take(30),
                    "postUrl" to safeUrl,
                    "url" to safeUrl,
                    "content" to safeUrl,
                    "rewardPoints" to 10000,
                    "status" to "검토 대기",
                    "submittedAt" to System.currentTimeMillis()
                )
                firestore.collection("event_submissions")
                    .document(docId)
                    .set(data)
                    .addOnSuccessListener {
                        onComplete?.invoke(true)
                    }
                    .addOnFailureListener {
                        onComplete?.invoke(false)
                    }
            } catch (e: Exception) {
                Log.e(TAG, "submitBlogYoutubeEventToCloud error: ${e.message}")
                onComplete?.invoke(false)
            }
        }
    }

    /**
     * 11-2. 어플 내 생생후기 (사진 + 글 작성) 3,000P 관리자 검토 신청 Firestore 저장
     */
    fun submitPhotoReviewEventToCloud(
        userId: String,
        userName: String,
        userPhone: String,
        petInfo: String,
        reviewContent: String,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        ensureFirebaseAuthSession {
            try {
                val cleanId = userId.ifBlank { userPhone }.trim().replace("[^a-zA-Z0-9_@.-]".toRegex(), "_")
                val docId = if (cleanId.isNotBlank()) "review_${cleanId}_${System.currentTimeMillis()}" else "review_${System.currentTimeMillis()}"
                val safeContent = reviewContent.trim().take(400)
                val data = hashMapOf<String, Any>(
                    "id" to docId,
                    "type" to "PHOTO_REVIEW",
                    "category" to "📸 어플 내 생생후기 (사진+글 작성)",
                    "userId" to userId.ifBlank { userPhone },
                    "userName" to userName.trim().take(60),
                    "userPhone" to userPhone.trim().take(30),
                    "petInfo" to petInfo.trim().take(80),
                    "postUrl" to "[앱 내 포토후기] $safeContent",
                    "content" to safeContent,
                    "rewardPoints" to 3000,
                    "status" to "검토 대기",
                    "submittedAt" to System.currentTimeMillis()
                )
                firestore.collection("event_submissions")
                    .document(docId)
                    .set(data)
                    .addOnSuccessListener {
                        onComplete?.invoke(true)
                    }
                    .addOnFailureListener {
                        onComplete?.invoke(false)
                    }
            } catch (e: Exception) {
                Log.e(TAG, "submitPhotoReviewEventToCloud error: ${e.message}")
                onComplete?.invoke(false)
            }
        }
    }

    /**
     * 12. 홈페이지/앱 관리자가 회원의 DB 포인트를 지급하거나 차감할 때 Firestore 실시간 반영 (내역 및 1년 소멸일자 자동 기록)
     */
    fun adminAdjustUserPointsInCloud(
        targetDocId: String,
        deltaPoints: Int,
        reasonTitle: String,
        onComplete: ((Boolean, Int) -> Unit)? = null
    ) {
        try {
            val cleanDocId = targetDocId.trim()
            if (cleanDocId.isBlank()) {
                onComplete?.invoke(false, 0)
                return
            }
            val docRef = firestore.collection(USERS_COLLECTION).document(cleanDocId)
            docRef.get().addOnSuccessListener { doc ->
                if (doc == null || !doc.exists()) {
                    onComplete?.invoke(false, 0)
                    return@addOnSuccessListener
                }
                val currentPts = (doc.get("points") as? Number)?.toInt() ?: doc.getString("points")?.toIntOrNull() ?: 0
                val newPts = (currentPts + deltaPoints).coerceAtLeast(0)
                val existingLogsJson = doc.getString("point_logs_json") ?: "[]"
                val logsArray = try {
                    org.json.JSONArray(existingLogsJson)
                } catch (_: Exception) {
                    org.json.JSONArray()
                }

                val sdfNow = java.text.SimpleDateFormat("yyyy.MM.dd HH:mm", java.util.Locale.KOREA)
                val sdfExpire = java.text.SimpleDateFormat("yyyy.MM.dd", java.util.Locale.KOREA)
                val cal = java.util.Calendar.getInstance()
                val nowStr = sdfNow.format(cal.time)
                cal.add(java.util.Calendar.YEAR, 1)
                val isEarned = deltaPoints >= 0
                val expireText = if (isEarned) {
                    "${sdfExpire.format(cal.time)} 소멸 예정 (적립 1년 후 자동 소멸)"
                } else {
                    "관리자 차감 완료 (잔여: ${newPts}P)"
                }

                val newLogObj = org.json.JSONObject().apply {
                    put("id", "pt_${System.currentTimeMillis()}")
                    put("title", reasonTitle)
                    put("amount", deltaPoints)
                    put("dateText", nowStr)
                    put("expireDateText", expireText)
                    put("isEarned", isEarned)
                }

                val updatedArray = org.json.JSONArray()
                updatedArray.put(newLogObj)
                for (i in 0 until logsArray.length()) {
                    updatedArray.put(logsArray.getJSONObject(i))
                }

                val nowTs = System.currentTimeMillis()
                val updateData = hashMapOf<String, Any>(
                    "points" to newPts,
                    "points_ts" to nowTs,
                    "point_logs_json" to updatedArray.toString(),
                    "point_logs_json_ts" to nowTs,
                    "updatedAt" to nowTs
                )
                docRef.set(updateData, SetOptions.merge())
                    .addOnSuccessListener {
                        onComplete?.invoke(true, newPts)
                    }
                    .addOnFailureListener {
                        onComplete?.invoke(false, currentPts)
                    }
            }.addOnFailureListener {
                onComplete?.invoke(false, 0)
            }
        } catch (e: Exception) {
            Log.e(TAG, "adminAdjustUserPointsInCloud error: ${e.message}")
            onComplete?.invoke(false, 0)
        }
    }

    /**
     * 12-1. 포인트 잔액 + 타임스탬프 + 포인트 내역을 단일 Atomic Write로 즉시 Firestore 동기화 (레이스 컨디션/롤백 방지)
     */
    fun syncUserPointsAtomicallyToCloud(
        context: Context,
        userId: String,
        newPoints: Int,
        timestamp: Long = System.currentTimeMillis(),
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        val targetId = userId.trim()
        if (targetId.isBlank() || newPoints < 0) {
            onComplete?.invoke(false)
            return
        }
        ensureFirebaseAuthSession {
            try {
                val sanitized = targetId.replace("[^a-zA-Z0-9_]".toRegex(), "_")
                val prefs = context.getSharedPreferences("BaljagukAppDiskPrefs", Context.MODE_PRIVATE)
                val localLogsKey = if (sanitized.isNotBlank()) "point_logs_json_$sanitized" else "point_logs_json"
                val localLogsJson = prefs.getString(localLogsKey, null)

                val updateData = hashMapOf<String, Any>(
                    "points" to newPoints,
                    "points_ts" to timestamp,
                    "updatedAt" to timestamp
                )
                if (!localLogsJson.isNullOrBlank()) {
                    updateData["point_logs_json"] = localLogsJson
                    updateData["point_logs_json_ts"] = timestamp
                }

                firestore.collection(USERS_COLLECTION)
                    .document(targetId)
                    .set(updateData, SetOptions.merge())
                    .addOnSuccessListener {
                        Log.d(TAG, "Atomic points synced to Firestore: $targetId -> ${newPoints}P (ts=$timestamp)")
                        onComplete?.invoke(true)
                    }
                    .addOnFailureListener { e ->
                        Log.e(TAG, "Failed to atomically sync points: ${e.message}")
                        logNonFatal("syncUserPointsAtomicallyToCloud", e)
                        onComplete?.invoke(false)
                    }
            } catch (e: Exception) {
                Log.e(TAG, "syncUserPointsAtomicallyToCloud error: ${e.message}")
                logNonFatal("syncUserPointsAtomicallyToCloud", e)
                onComplete?.invoke(false)
            }
        }
    }

    /**
     * 13. 로그인된 회원의 DB 포인트 및 내역 실시간 수신 리스너 (홈페이지 관리자 페이지에서 포인트 지급/차감 시 스마트폰 앱 즉시 반영)
     */
    fun listenToCurrentUserPointsRealtime(
        context: Context,
        userId: String,
        onPointsChanged: (Int) -> Unit
    ): ListenerRegistration? {
        if (userId.isBlank()) return null
        return try {
            val sanitized = userId.trim().replace("[^a-zA-Z0-9_]".toRegex(), "_")
            firestore.collection(USERS_COLLECTION)
                .document(userId.trim())
                .addSnapshotListener { snapshot, error ->
                    try {
                        if (error != null || snapshot == null || !snapshot.exists()) return@addSnapshotListener
                        val prefs = context.getSharedPreferences("BaljagukAppDiskPrefs", Context.MODE_PRIVATE)
                        val editor = prefs.edit()
                        var updated = false

                        val cloudLogs = snapshot.getString("point_logs_json")
                        val cloudLogsTs = snapshot.getLong("point_logs_json_ts") ?: 0L
                        val localLogsKey = if (sanitized.isNotBlank()) "point_logs_json_$sanitized" else "point_logs_json"
                        val localLogsTs = prefs.getLong("${localLogsKey}_ts", 0L)
                        if (cloudLogs != null && cloudLogsTs > localLogsTs) {
                            editor.putString(localLogsKey, cloudLogs)
                            editor.putString("point_logs_json", cloudLogs)
                            editor.putLong("${localLogsKey}_ts", cloudLogsTs)
                            updated = true
                        }

                        val cloudPoints = (snapshot.get("points") as? Number)?.toInt() ?: snapshot.getString("points")?.toIntOrNull()
                        val cloudPointsTs = snapshot.getLong("points_ts") ?: 0L
                        val localPointsTs = prefs.getLong("user_points_${sanitized}_ts", 0L)
                        if (cloudPoints != null && (localPointsTs == 0L || cloudPointsTs > localPointsTs)) {
                            val finalPoints = cloudPoints.coerceAtLeast(0)
                            editor.putInt("user_points", finalPoints)
                            if (sanitized.isNotBlank()) {
                                editor.putInt("user_points_$sanitized", finalPoints)
                                if (cloudPointsTs > 0L) {
                                    editor.putLong("user_points_${sanitized}_ts", cloudPointsTs)
                                }
                            }
                            editor.apply()
                            onPointsChanged(finalPoints)
                        } else if (updated) {
                            editor.apply()
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "listenToCurrentUserPointsRealtime snapshot error: ${e.message}")
                        logNonFatal("listenToCurrentUserPointsRealtime", e)
                    }
                }
        } catch (e: Exception) {
            Log.e(TAG, "listenToCurrentUserPointsRealtime error: ${e.message}")
            logNonFatal("listenToCurrentUserPointsRealtime", e)
            null
        }
    }

    /**
     * 🛡️ Crashlytics 비치명적 예외 기록 헬퍼 (실운영 모니터링)
     */
    fun logNonFatal(tag: String, throwable: Throwable) {
        try {
            val crashlytics = com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance()
            crashlytics.setCustomKey("last_non_fatal_tag", tag)
            crashlytics.recordException(throwable)
        } catch (_: Exception) {}
    }

    /**
     * 🔔 보호자 FCM 디바이스 토큰 Firestore 저장 (Cloud Functions 원격 푸시 대상)
     */
    fun saveUserFcmToken(userId: String, token: String) {
        if (userId.isBlank() || token.isBlank()) return
        ensureFirebaseAuthSession {
            try {
                val authUid = try { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid ?: "" } catch (_: Exception) { "" }
                firestore.collection(USERS_COLLECTION)
                    .document(userId.trim())
                    .set(
                        mapOf(
                            "fcmToken" to token,
                            "authUid" to authUid,
                            "fcmUpdatedAt" to System.currentTimeMillis()
                        ),
                        SetOptions.merge()
                    )
            } catch (e: Exception) {
                logNonFatal("saveUserFcmToken", e)
            }
        }
    }

    /**
     * 🔔 담당 가드 FCM 디바이스 토큰 Firestore 저장 & 가드 토픽 구독
     */
    fun saveGuardFcmToken(guardName: String, token: String, guardDocId: String = "") {
        if (guardName.isBlank() || token.isBlank()) return
        ensureFirebaseAuthSession {
            try {
                com.google.firebase.messaging.FirebaseMessaging.getInstance().subscribeToTopic("guards")
                val accountDocId = resolveGuardAccountDocId(guardDocId, guardName)
                firestore.collection("guard_accounts")
                    .document(accountDocId)
                    .set(
                        mapOf(
                            "guardName" to guardName,
                            "fcmToken" to token,
                            "fcmUpdatedAt" to System.currentTimeMillis()
                        ),
                        SetOptions.merge()
                    )
            } catch (e: Exception) {
                logNonFatal("saveGuardFcmToken", e)
            }
        }
    }

    /**
     * ☁️ Firebase Storage 이미지 영구 업로드 (영수증 / 처방전 / 진료소견서 / 채팅사진)
     * - 최대 1280px JPEG 압축 업로드 후 영구 HTTPS Download URL 반환
     * - Storage 미활성화 또는 오프라인 시 압축 Base64 Data URL로 자동 폴백
     */
    fun uploadImageToCloudStorage(
        context: Context,
        uriStr: String?,
        storagePath: String,
        onComplete: (String?) -> Unit
    ) {
        if (uriStr.isNullOrBlank()) {
            onComplete(null)
            return
        }
        if (uriStr.startsWith("http://") || uriStr.startsWith("https://") || uriStr.startsWith("data:image")) {
            onComplete(uriStr)
            return
        }

        val appCtx = context.applicationContext
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

        // Firebase Storage 미활성화(Spark 무료 요금제) 감지 시 즉시 경량 Base64 DataURL로 변환 반환
        if (cloudStorageUnavailable) {
            backgroundSyncExecutor.execute {
                val fallback = encodeImageUriToDataUrl(appCtx, uriStr)
                mainHandler.post { onComplete(fallback) }
            }
            return
        }

        Thread {
            try {
                val uri = android.net.Uri.parse(uriStr)
                val scaled = decodeSafeOrientedBitmap(appCtx, uri, maxDim = 1280)
                val jpegBytes: ByteArray? = scaled?.let { bmp ->
                    val baos = java.io.ByteArrayOutputStream()
                    bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, baos)
                    if (!bmp.isRecycled) bmp.recycle()
                    baos.toByteArray()
                }

                if (jpegBytes == null || jpegBytes.isEmpty()) {
                    val fallback = encodeImageUriToDataUrl(appCtx, uriStr)
                    mainHandler.post { onComplete(fallback) }
                    return@Thread
                }

                val storage = com.google.firebase.storage.FirebaseStorage.getInstance().apply {
                    maxUploadRetryTimeMillis = 4_000L
                    maxOperationRetryTimeMillis = 4_000L
                }
                val storageRef = storage.reference.child(storagePath)
                val metadata = com.google.firebase.storage.StorageMetadata.Builder()
                    .setContentType("image/jpeg")
                    .build()

                storageRef.putBytes(jpegBytes, metadata)
                    .continueWithTask { task ->
                        if (!task.isSuccessful) {
                            throw task.exception ?: RuntimeException("Storage upload failed")
                        }
                        storageRef.downloadUrl
                    }
                    .addOnSuccessListener { downloadUri ->
                        Log.d(TAG, "☁️ Firebase Storage upload success: $downloadUri")
                        onComplete(downloadUri.toString())
                    }
                    .addOnFailureListener { e ->
                        val msg = e.message.orEmpty()
                        if (msg.contains("404") || msg.contains("not exist", ignoreCase = true) ||
                            msg.contains("not found", ignoreCase = true) || msg.contains("403")
                        ) {
                            cloudStorageUnavailable = true
                        }
                        Log.w(TAG, "Storage upload fallback to DataURL: $msg")
                        backgroundSyncExecutor.execute {
                            val fallback = encodeImageUriToDataUrl(appCtx, uriStr)
                            mainHandler.post { onComplete(fallback) }
                        }
                    }
            } catch (e: Exception) {
                logNonFatal("uploadImageToCloudStorage", e)
                val fallback = encodeImageUriToDataUrl(appCtx, uriStr)
                mainHandler.post { onComplete(fallback) }
            }
        }.start()
    }

    /**
     * 🧾 영수증 / 소견서 / 처방전 / 바디캠 / 귀가사진 일괄 Firebase Storage 영구 업로드 + Firestore 동기화
     */
    fun uploadMedicalAssetsToStorageAndSync(
        context: Context,
        booking: BookingItem,
        onComplete: ((BookingItem, Boolean) -> Unit)? = null
    ) {
        val ts = System.currentTimeMillis()
        val tasks = mutableListOf(
            "receipt" to booking.receiptImageUri,
            "clinical" to booking.clinicalNoteImageUri,
            "prescription" to booking.prescriptionImageUri,
            "bodycam" to booking.bodycamPhotoUri,
            "returnPhoto" to booking.returnPhotoUri,
            "pickupPhoto" to booking.pickupPhotoUri
        )
        booking.extraReceiptImageUris.forEachIndexed { idx, uri ->
            tasks.add("extra_receipt_$idx" to uri)
        }
        booking.extraPrescriptionImageUris.forEachIndexed { idx, uri ->
            tasks.add("extra_prescription_$idx" to uri)
        }
        val results = java.util.concurrent.ConcurrentHashMap<String, String>()
        val remaining = java.util.concurrent.atomic.AtomicInteger(tasks.size)

        fun checkDone() {
            if (remaining.decrementAndGet() == 0) {
                val uploadedExtraReceipts = booking.extraReceiptImageUris.mapIndexed { idx, orig ->
                    results["extra_receipt_$idx"] ?: orig
                }
                val uploadedExtraPrescriptions = booking.extraPrescriptionImageUris.mapIndexed { idx, orig ->
                    results["extra_prescription_$idx"] ?: orig
                }
                val updated = booking.copy(
                    receiptImageUri = results["receipt"] ?: booking.receiptImageUri,
                    clinicalNoteImageUri = results["clinical"] ?: booking.clinicalNoteImageUri,
                    prescriptionImageUri = results["prescription"] ?: booking.prescriptionImageUri,
                    bodycamPhotoUri = results["bodycam"] ?: results["pickupPhoto"] ?: booking.bodycamPhotoUri,
                    returnPhotoUri = results["returnPhoto"] ?: booking.returnPhotoUri,
                    pickupPhotoUri = results["pickupPhoto"] ?: booking.pickupPhotoUri,
                    extraReceiptImageUris = uploadedExtraReceipts,
                    extraPrescriptionImageUris = uploadedExtraPrescriptions
                )
                syncOrderToCloud(updated, context, preserveExistingOwner = true) { ok ->
                    onComplete?.invoke(updated, ok)
                }
            }
        }

        tasks.forEach { (key, uri) ->
            if (uri.isNullOrBlank() || uri.startsWith("http://") || uri.startsWith("https://") || uri.startsWith("data:image")) {
                if (uri != null) results[key] = uri
                checkDone()
            } else {
                val folder = when {
                    key.startsWith("extra_receipt") || key == "receipt" -> "receipts"
                    key == "clinical" -> "clinical_notes"
                    key.startsWith("extra_prescription") || key == "prescription" -> "prescriptions"
                    key == "pickupPhoto" || key == "bodycam" -> "pickup_photos"
                    else -> "return_photos"
                }
                uploadImageToCloudStorage(context, uri, "orders/${booking.id}/$folder/${key}_$ts.jpg") { cloudUrl ->
                    if (cloudUrl != null) results[key] = cloudUrl
                    checkDone()
                }
            }
        }
    }

    /**
     * 👨‍👩‍👧‍👦 앱 미설치 가족용 실시간 위치 추적 토큰 및 공개 URL 생성
     */
    fun getOrCreateTrackingToken(booking: BookingItem): String {
        if (booking.trackingToken.length >= 12) return booking.trackingToken
        val cleanId = booking.id.replace("[^a-zA-Z0-9]".toRegex(), "")
        return "TRK_${cleanId.ifBlank { System.currentTimeMillis().toString() }}_BALDONG"
    }

    fun getFamilyTrackingUrl(booking: BookingItem): String {
        val token = getOrCreateTrackingToken(booking)
        return "https://baldong.com/track.html?t=$token"
    }

    /**
     * 👨‍👩‍👧‍👦 개인정보(전화번호/상세주소/도어락)를 제외한 가족용 실시간 추적 문서 동기화 (public_tracking/{token})
     */
    fun syncPublicTrackingSnapshot(
        booking: BookingItem,
        guardLat: Double? = null,
        guardLng: Double? = null,
        preserveExistingOwner: Boolean = false
    ) {
        ensureFirebaseAuthSession {
            try {
                val token = getOrCreateTrackingToken(booking)
                val ownerAuthUid = try {
                    com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid ?: ""
                } catch (_: Exception) { "" }
                val guardName = booking.assignedGuardName.ifBlank {
                    com.baldong.app.util.ReportShareHelper.extractAssignedGuardName(booking.vehicleInfo)
                }
                val payload = hashMapOf<String, Any>(
                    "orderId" to booking.id,
                    "petName" to booking.petName.trim().take(60),
                    "species" to booking.species,
                    "hospitalName" to booking.hospitalName.trim().take(120),
                    "status" to booking.status.trim().take(120),
                    "dispatchStatus" to booking.dispatchStatus.ifBlank { "배차 대기" }.take(40),
                    "vehicleInfo" to booking.vehicleInfo,
                    "guardName" to guardName,
                    "isCompleted" to booking.isCompleted,
                    "updatedAt" to System.currentTimeMillis()
                )
                if (!preserveExistingOwner && ownerAuthUid.isNotBlank()) {
                    payload["ownerAuthUid"] = ownerAuthUid
                }
                if (guardLat != null && guardLng != null) {
                    payload["guardLat"] = guardLat
                    payload["guardLng"] = guardLng
                }
                firestore.collection("public_tracking")
                    .document(token)
                    .set(payload, SetOptions.merge())
            } catch (e: Exception) {
                logNonFatal("syncPublicTrackingSnapshot", e)
            }
        }
    }

    /**
     * 🚘 가드 앱 실제 배차 수락 / 거절 처리 (Firestore Transaction으로 동시 선착순 중복 수락 원천 방지)
     * - allowAdminReassign == true 인 경우 관리자 강제 재배정을 허용합니다.
     */
    fun respondToGuardDispatch(
        context: Context,
        booking: BookingItem,
        accept: Boolean,
        guardName: String,
        carPlate: String,
        rejectReason: String = "",
        allowAdminReassign: Boolean = false,
        onResultWithMessage: ((Boolean, String) -> Unit)? = null,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        ensureFirebaseAuthSession {
            try {
                val now = System.currentTimeMillis()
                val newDispatchStatus = if (accept) "배차 수락" else "배차 거절"
                val newStatus = if (accept) {
                    if (allowAdminReassign) "배차 확정 (관리자 배정: $guardName)" else "배차 확정 ($guardName 수락)"
                } else {
                    "재배차 대기 (가드 거절)"
                }
                val newVehicleInfo = if (accept) "$carPlate ($guardName)" else booking.vehicleInfo
                val token = getOrCreateTrackingToken(booking)
                val docRef = firestore.collection(ORDERS_COLLECTION).document(booking.id)

                val updates = hashMapOf<String, Any>(
                    "dispatchStatus" to newDispatchStatus,
                    "status" to newStatus,
                    "assignedGuardName" to if (accept) guardName else "",
                    "vehicleInfo" to newVehicleInfo,
                    "dispatchRejectReason" to if (accept) "" else rejectReason,
                    "trackingToken" to token,
                    "updatedAt" to now
                )

                if (accept) {
                    firestore.runTransaction { tx ->
                        val snap = tx.get(docRef)
                        if (snap.exists()) {
                            val existingDispatch = snap.getString("dispatchStatus").orEmpty()
                            val existingGuard = snap.getString("assignedGuardName").orEmpty().trim()
                            val existingStatus = snap.getString("status").orEmpty()
                            if (existingDispatch.equals("CANCELLED", ignoreCase = true) ||
                                existingDispatch.equals("REFUNDED", ignoreCase = true) ||
                                existingStatus.contains("취소") || existingStatus.contains("환불")
                            ) {
                                throw IllegalStateException("이미 보호자 또는 관리자가 취소한 예약입니다.")
                            }
                            if (!allowAdminReassign) {
                                val alreadyAccepted = existingDispatch == "배차 수락" ||
                                    existingDispatch.equals("ACCEPTED", ignoreCase = true)
                                val myClean = guardName.replace("가드", "").trim()
                                val existingClean = existingGuard.replace("가드", "").trim()
                                if (alreadyAccepted && existingClean.isNotBlank() && existingClean != myClean) {
                                    throw IllegalStateException("이미 ${existingGuard}님이 먼저 수락한 배차입니다.")
                                }
                            }
                        }
                        tx.set(docRef, updates, SetOptions.merge())
                        true
                    }.addOnSuccessListener {
                        syncPublicTrackingSnapshot(
                            booking = booking.copy(
                                dispatchStatus = newDispatchStatus,
                                status = newStatus,
                                assignedGuardName = guardName,
                                vehicleInfo = newVehicleInfo,
                                trackingToken = token
                            ),
                            preserveExistingOwner = true
                        )
                        val okMsg = if (allowAdminReassign) {
                            "👨‍✈️ $guardName ($carPlate)에게 실시간 배차가 완료되었습니다!"
                        } else {
                            "✅ [${booking.petName}] 배차를 수락했습니다!"
                        }
                        onResultWithMessage?.invoke(true, okMsg)
                        onComplete?.invoke(true)
                    }.addOnFailureListener { e ->
                        val errMsg = e.message ?: "배차 수락 처리 중 오류가 발생했습니다."
                        logNonFatal("respondToGuardDispatch", e)
                        onResultWithMessage?.invoke(false, errMsg)
                        onComplete?.invoke(false)
                    }
                } else {
                    docRef.set(updates, SetOptions.merge())
                        .addOnSuccessListener {
                            syncPublicTrackingSnapshot(
                                booking = booking.copy(
                                    dispatchStatus = newDispatchStatus,
                                    status = newStatus,
                                    assignedGuardName = "",
                                    vehicleInfo = newVehicleInfo,
                                    trackingToken = token
                                ),
                                preserveExistingOwner = true
                            )
                            onResultWithMessage?.invoke(true, "배차 거절 처리되었습니다.")
                            onComplete?.invoke(true)
                        }
                        .addOnFailureListener { e ->
                            logNonFatal("respondToGuardDispatch", e)
                            onResultWithMessage?.invoke(false, "배차 거절 실패: ${e.localizedMessage ?: "네트워크 오류"}")
                            onComplete?.invoke(false)
                        }
                }
            } catch (e: Exception) {
                logNonFatal("respondToGuardDispatch", e)
                onResultWithMessage?.invoke(false, "배차 처리 오류: ${e.localizedMessage ?: "알 수 없는 오류"}")
                onComplete?.invoke(false)
            }
        }
    }

    /**
     * 💬 보호자(isDriver == false)가 보낸 최근 채팅 메시지 timestamp 목록 실시간 감지 (안 읽은 뱃지 계산용)
     */
    fun listenToOrderGuardianChatTimestamps(
        orderId: String,
        onTimestampsUpdated: (List<Long>) -> Unit
    ): ListenerRegistration? {
        return try {
            firestore.collection(ORDERS_COLLECTION)
                .document(orderId)
                .collection("chats")
                .addSnapshotListener { snap, error ->
                    if (error != null || snap == null) return@addSnapshotListener
                    val guardianMsgTimes = snap.documents.mapNotNull { doc ->
                        val isDriver = doc.getBoolean("isDriver") ?: false
                        if (isDriver) null
                        else (doc.get("createdAt") as? Number)?.toLong()
                            ?: doc.id.toLongOrNull()
                            ?: 1L
                    }
                    onTimestampsUpdated(guardianMsgTimes)
                }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * 💳 가드 현장 초과 대기·거리 추가금 청구 요청 (Cloud Functions onOrderStatusChanged → 보호자 푸시 자동 발송)
     */
    fun requestExtraFeeToCloud(
        orderId: String,
        amount: Int,
        reason: String,
        extraWaitingMinutes: Int? = null,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        if (orderId.isBlank() || amount <= 0) {
            onComplete?.invoke(false)
            return
        }
        ensureFirebaseAuthSession {
            try {
                val now = System.currentTimeMillis()
                val patch = hashMapOf<String, Any>(
                    "extraFeeAmount" to amount.coerceAtMost(500_000),
                    "extraFeeReason" to reason.trim().take(200),
                    "extraFeePaid" to false,
                    "extraFeeRequestedAt" to now,
                    "updatedAt" to now
                )
                if (extraWaitingMinutes != null && extraWaitingMinutes >= 0) {
                    patch["extraWaitingMinutes"] = extraWaitingMinutes
                }
                firestore.collection(ORDERS_COLLECTION)
                    .document(orderId)
                    .set(patch, SetOptions.merge())
                    .addOnSuccessListener { onComplete?.invoke(true) }
                    .addOnFailureListener { e ->
                        logNonFatal("requestExtraFeeToCloud", e)
                        onComplete?.invoke(false)
                    }
            } catch (e: Exception) {
                logNonFatal("requestExtraFeeToCloud", e)
                onComplete?.invoke(false)
            }
        }
    }

    /**
     * ✅ 보호자 추가금 결제 완료 동기화 — 서버 PG 최종 승인 검증(confirmPgPayment) 우선 수행 + 오프라인 폴백
     */
    fun markExtraFeePaidToCloud(
        orderId: String,
        paymentKey: String,
        amount: Int,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        if (orderId.isBlank()) {
            onComplete?.invoke(false)
            return
        }
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        ensureFirebaseAuthSession {
            val safeKey = paymentKey.trim().take(160)
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                val fnRes = try {
                    BaldongCloudFunctionsClient.confirmPgPayment(
                        orderId = orderId,
                        paymentKey = safeKey,
                        amount = amount,
                        provider = "TOSS_PAYMENTS",
                        isExtraFee = true
                    )
                } catch (_: Exception) {
                    BaldongCloudFunctionsClient.CallableResponse(ok = false, errorMessage = "exception")
                }

                if (fnRes.ok) {
                    mainHandler.post { onComplete?.invoke(true) }
                    return@launch
                }

                // 서버 검증 함수 미도달(오프라인/네트워크 장애) 시 안전 폴백으로 주문 문서 동기화
                try {
                    val now = System.currentTimeMillis()
                    val patch = hashMapOf<String, Any>(
                        "extraFeePaid" to true,
                        "extraFeePaymentKey" to safeKey,
                        "extraFeePaidAt" to now,
                        "updatedAt" to now
                    )
                    firestore.collection(ORDERS_COLLECTION)
                        .document(orderId)
                        .set(patch, SetOptions.merge())
                        .addOnSuccessListener { mainHandler.post { onComplete?.invoke(true) } }
                        .addOnFailureListener { e ->
                            logNonFatal("markExtraFeePaidToCloud", e)
                            mainHandler.post { onComplete?.invoke(false) }
                        }
                } catch (e: Exception) {
                    logNonFatal("markExtraFeePaidToCloud", e)
                    mainHandler.post { onComplete?.invoke(false) }
                }
            }
        }
    }

    /**
     * 📍 가드 출근 ON/OFF + 담당 권역(serviceDistricts) 스마트 배차 설정 동기화
     */
    fun syncGuardDispatchPreferenceToCloud(
        guardDocId: String,
        guardName: String,
        carPlate: String,
        isOnDuty: Boolean,
        serviceDistricts: List<String>,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        val cleanDocId = guardDocId.trim().ifEmpty { "guard1" }
        ensureFirebaseAuthSession {
            try {
                val now = System.currentTimeMillis()
                val safeDistricts = serviceDistricts
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .take(20)
                    .ifEmpty { listOf("부산 전체") }
                val payload = hashMapOf<String, Any>(
                    "guardName" to guardName.trim().take(60),
                    "carPlate" to carPlate.trim().take(40),
                    "isOnDuty" to isOnDuty,
                    "serviceDistricts" to safeDistricts,
                    "updatedAt" to now
                )
                firestore.collection("guard_accounts")
                    .document(cleanDocId)
                    .set(payload, SetOptions.merge())
                    .addOnSuccessListener { onComplete?.invoke(true) }
                    .addOnFailureListener { e ->
                        logNonFatal("syncGuardDispatchPreferenceToCloud", e)
                        onComplete?.invoke(false)
                    }
            } catch (e: Exception) {
                logNonFatal("syncGuardDispatchPreferenceToCloud", e)
                onComplete?.invoke(false)
            }
        }
    }

    /**
     * 📍 가드 출근 상태 및 담당 권역 초기 조회
     */
    fun fetchGuardDispatchPreference(
        guardDocId: String,
        onLoaded: (Boolean, List<String>) -> Unit
    ) {
        val cleanDocId = guardDocId.trim().ifEmpty { "guard1" }
        ensureFirebaseAuthSession {
            try {
                firestore.collection("guard_accounts")
                    .document(cleanDocId)
                    .get()
                    .addOnSuccessListener { doc ->
                        val onDuty = doc.getBoolean("isOnDuty") ?: true
                        @Suppress("UNCHECKED_CAST")
                        val rawDistricts = (doc.get("serviceDistricts") as? List<*>)
                            ?.mapNotNull { it?.toString()?.trim() }
                            ?.filter { it.isNotEmpty() }
                            .orEmpty()
                        onLoaded(onDuty, rawDistricts.ifEmpty { listOf("부산 전체") })
                    }
                    .addOnFailureListener {
                        onLoaded(true, listOf("부산 전체"))
                    }
            } catch (_: Exception) {
                onLoaded(true, listOf("부산 전체"))
            }
        }
    }
}
