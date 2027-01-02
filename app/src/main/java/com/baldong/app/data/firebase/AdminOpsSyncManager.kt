package com.baldong.app.data.firebase

import android.content.Context
import android.util.Log
import com.baldong.app.data.model.BookingItem
import com.baldong.app.data.model.ChatMessage
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions

/**
 * 🛡️ 관리자 관제·정산·SOS·가드 실시간 출근상태·예약수정·채팅안읽음·체중기록 클라우드 동기화 매니저
 */
object AdminOpsSyncManager {

    private const val TAG = "BaldongAdminOpsSync"
    private const val ORDERS_COLLECTION = "orders"
    private const val USERS_COLLECTION = "users"
    private const val SOS_COLLECTION = "guard_sos_alerts"
    private const val SETTLEMENT_COLLECTION = "settlement_requests"
    private const val GUARD_ACCOUNTS_COLLECTION = "guard_accounts"
    private const val GUARD_LIVE_COLLECTION = "guard_live"

    private val firestore: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance()
    }

    data class GuardSosAlert(
        val id: String = "",
        val guardName: String = "",
        val carPlate: String = "",
        val lat: Double = 0.0,
        val lng: Double = 0.0,
        val reason: String = "",
        val status: String = "긴급 접수",
        val createdAt: Long = 0L,
        val resolvedAt: Long = 0L,
        val resolvedBy: String = ""
    ) {
        val isActive: Boolean
            get() = !status.contains("완료") && !status.contains("해제") && !status.equals("RESOLVED", ignoreCase = true)
    }

    data class GuardLiveStatus(
        val docId: String = "",
        val guardName: String = "",
        val carPlate: String = "",
        val isOnline: Boolean = false,
        val isOnDuty: Boolean = true,
        val serviceDistricts: List<String> = listOf("부산 전체"),
        val lat: Double = 0.0,
        val lng: Double = 0.0,
        val updatedAt: Long = 0L
    )

    /**
     * 🚨 1. 가드 현장 응급 SOS 알림 실시간 수신 리스너 (관리자 앱 전용)
     */
    fun listenToGuardSosAlerts(
        onUpdated: (List<GuardSosAlert>) -> Unit
    ): ListenerRegistration? {
        return try {
            firestore.collection(SOS_COLLECTION)
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) {
                        if (error != null) Log.w(TAG, "listenToGuardSosAlerts error: ${error.message}")
                        return@addSnapshotListener
                    }
                    val list = snapshot.documents.map { doc ->
                        GuardSosAlert(
                            id = doc.id,
                            guardName = doc.getString("guardName") ?: "담당 가드",
                            carPlate = doc.getString("carPlate") ?: "",
                            lat = doc.getDouble("lat") ?: 0.0,
                            lng = doc.getDouble("lng") ?: 0.0,
                            reason = doc.getString("reason") ?: "현장 긴급 호출",
                            status = doc.getString("status") ?: "긴급 접수",
                            createdAt = doc.getLong("createdAt") ?: 0L,
                            resolvedAt = doc.getLong("resolvedAt") ?: 0L,
                            resolvedBy = doc.getString("resolvedBy") ?: ""
                        )
                    }.sortedWith(compareByDescending<GuardSosAlert> { it.isActive }.thenByDescending { it.createdAt })
                    onUpdated(list)
                }
        } catch (e: Exception) {
            Log.e(TAG, "listenToGuardSosAlerts exception: ${e.message}")
            null
        }
    }

    /**
     * 🚨 1-1. 관리자 SOS 긴급 호출 확인/처리 완료 반영
     */
    fun resolveGuardSosAlert(
        alertId: String,
        resolverName: String = "총괄 관리자",
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        try {
            val updates = hashMapOf<String, Any>(
                "status" to "처리 완료",
                "resolvedAt" to System.currentTimeMillis(),
                "resolvedBy" to resolverName
            )
            firestore.collection(SOS_COLLECTION)
                .document(alertId)
                .set(updates, SetOptions.merge())
                .addOnSuccessListener { onComplete?.invoke(true) }
                .addOnFailureListener { e ->
                    Log.e(TAG, "resolveGuardSosAlert error: ${e.message}")
                    onComplete?.invoke(false)
                }
        } catch (e: Exception) {
            Log.e(TAG, "resolveGuardSosAlert exception: ${e.message}")
            onComplete?.invoke(false)
        }
    }

    /**
     * 💸 2. 전체 가드 주간 정산 입금 신청 실시간 수신 리스너 (관리자 앱 전용)
     */
    fun listenToAllSettlementRequests(
        onUpdated: (List<FirebaseSyncManager.GuardSettlementRequest>) -> Unit
    ): ListenerRegistration? {
        return try {
            firestore.collection(SETTLEMENT_COLLECTION)
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) {
                        if (error != null) Log.w(TAG, "listenToAllSettlementRequests error: ${error.message}")
                        return@addSnapshotListener
                    }
                    val list = snapshot.documents.map { doc ->
                        FirebaseSyncManager.GuardSettlementRequest(
                            id = doc.id,
                            guardName = doc.getString("guardName") ?: "담당 가드",
                            carPlate = doc.getString("carPlate") ?: "",
                            bankAccount = doc.getString("bankAccount") ?: "",
                            grossAmount = (doc.get("grossAmount") as? Number)?.toInt() ?: 0,
                            netAmount = (doc.get("netAmount") as? Number)?.toInt() ?: 0,
                            orderCount = (doc.get("orderCount") as? Number)?.toInt() ?: 0,
                            status = doc.getString("status") ?: "입금 대기",
                            requestedAt = doc.getLong("requestedAt") ?: 0L
                        )
                    }.sortedWith(
                        compareByDescending<FirebaseSyncManager.GuardSettlementRequest> { it.status == "입금 대기" }
                            .thenByDescending { it.requestedAt }
                    )
                    onUpdated(list)
                }
        } catch (e: Exception) {
            Log.e(TAG, "listenToAllSettlementRequests exception: ${e.message}")
            null
        }
    }

    /**
     * 💸 2-1. 관리자 주간 정산 승인("입금 완료") / 반려("반려") 처리
     * - 반려 시 연결된 orderIds의 isSettled=false 잠금 자동 롤백 (가드 재신청 보장)
     * - 승인 시 해당 가드 계정의 netEarnings 적립금 자동 차감 (웹 관리자 포털과 100% 동일 로직)
     */
    fun updateSettlementRequestStatus(
        requestId: String,
        newStatus: String,
        adminName: String = "총괄 관리자",
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        try {
            val now = System.currentTimeMillis()
            val reqRef = firestore.collection(SETTLEMENT_COLLECTION).document(requestId)
            reqRef.get()
                .addOnSuccessListener { snap ->
                    val currentStatus = snap?.getString("status").orEmpty()
                    if (snap != null && snap.exists() && currentStatus.isNotBlank() && currentStatus != "입금 대기") {
                        onComplete?.invoke(false)
                        return@addOnSuccessListener
                    }

                    val orderIds = (snap?.get("orderIds") as? List<*>)
                        ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotBlank() } }
                        ?.distinct()
                        ?: emptyList()
                    val guardName = snap?.getString("guardName").orEmpty().trim()
                    val netAmount = (snap?.get("netAmount") as? Number)?.toInt() ?: 0

                    val batch = firestore.batch()
                    val updates = hashMapOf<String, Any>(
                        "status" to newStatus,
                        "processedBy" to adminName,
                        "processedAt" to now
                    )
                    batch.set(reqRef, updates, SetOptions.merge())

                    if (newStatus == "반려" && orderIds.isNotEmpty()) {
                        orderIds.forEach { oid ->
                            val orderRef = firestore.collection(ORDERS_COLLECTION).document(oid)
                            batch.set(
                                orderRef,
                                mapOf(
                                    "isSettled" to false,
                                    "settledRequestId" to com.google.firebase.firestore.FieldValue.delete(),
                                    "updatedAt" to now
                                ),
                                SetOptions.merge()
                            )
                        }
                    }

                    batch.commit()
                        .addOnSuccessListener {
                            if (newStatus == "입금 완료" && guardName.isNotBlank() && netAmount > 0) {
                                // 가드 계정의 netEarnings 적립금 차감 (웹 관리자 포털과 동기화)
                                firestore.collection(GUARD_ACCOUNTS_COLLECTION)
                                    .whereEqualTo("guardName", guardName)
                                    .limit(3)
                                    .get()
                                    .addOnSuccessListener { guardSnaps ->
                                        val gDoc = guardSnaps.documents.firstOrNull()
                                        if (gDoc != null) {
                                            val curNet = (gDoc.get("netEarnings") as? Number)?.toInt() ?: 0
                                            if (curNet > 0) {
                                                val nextNet = (curNet - netAmount).coerceAtLeast(0)
                                                gDoc.reference.set(
                                                    mapOf("netEarnings" to nextNet, "updatedAt" to now),
                                                    SetOptions.merge()
                                                )
                                            }
                                        }
                                    }
                            }
                            onComplete?.invoke(true)
                        }
                        .addOnFailureListener { e ->
                            Log.e(TAG, "updateSettlementRequestStatus batch error: ${e.message}")
                            onComplete?.invoke(false)
                        }
                }
                .addOnFailureListener { e ->
                    Log.e(TAG, "updateSettlementRequestStatus get error: ${e.message}")
                    onComplete?.invoke(false)
                }
        } catch (e: Exception) {
            Log.e(TAG, "updateSettlementRequestStatus exception: ${e.message}")
            onComplete?.invoke(false)
        }
    }

    /**
     * 🟢 3. 전체 가드 출근/운행 가능 상태(ON/OFF) 실시간 감시 (guard_accounts + guard_live 병합)
     */
    fun listenToAllGuardLiveStatuses(
        onUpdated: (List<GuardLiveStatus>) -> Unit
    ): List<ListenerRegistration> {
        val registrations = mutableListOf<ListenerRegistration>()
        val byName = LinkedHashMap<String, GuardLiveStatus>()

        fun emit() {
            onUpdated(byName.values.sortedWith(compareByDescending<GuardLiveStatus> { it.isOnline }.thenByDescending { it.updatedAt }))
        }

        try {
            val regAccounts = firestore.collection(GUARD_ACCOUNTS_COLLECTION)
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) return@addSnapshotListener
                    for (doc in snapshot.documents) {
                        if (doc.getBoolean("deleted") == true || doc.getBoolean("isDeleted") == true) continue
                        val gName = doc.getString("guardName")?.trim().orEmpty()
                        if (gName.isBlank()) continue
                        val prev = byName[gName]
                        val acctLat = doc.getDouble("lat") ?: 0.0
                        val acctLng = doc.getDouble("lng") ?: 0.0
                        val onDuty = doc.getBoolean("isOnDuty") ?: prev?.isOnDuty ?: true
                        val resolvedOnline = doc.getBoolean("isOnline") ?: prev?.isOnline ?: onDuty
                        @Suppress("UNCHECKED_CAST")
                        val rawDistricts = (doc.get("serviceDistricts") as? List<*>)
                            ?.mapNotNull { it?.toString()?.trim() }
                            ?.filter { it.isNotEmpty() }
                            .orEmpty()
                        val districts = rawDistricts.ifEmpty { prev?.serviceDistricts ?: listOf("부산 전체") }
                        byName[gName] = GuardLiveStatus(
                            docId = doc.id,
                            guardName = gName,
                            carPlate = doc.getString("carPlate") ?: prev?.carPlate.orEmpty(),
                            isOnline = resolvedOnline,
                            isOnDuty = onDuty,
                            serviceDistricts = districts,
                            lat = prev?.lat?.takeIf { it > 1.0 } ?: acctLat,
                            lng = prev?.lng?.takeIf { it > 1.0 } ?: acctLng,
                            updatedAt = maxOf(doc.getLong("updatedAt") ?: 0L, prev?.updatedAt ?: 0L)
                        )
                    }
                    emit()
                }
            registrations.add(regAccounts)

            val regLive = firestore.collection(GUARD_LIVE_COLLECTION)
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) return@addSnapshotListener
                    for (doc in snapshot.documents) {
                        val gName = doc.getString("guardName")?.trim().orEmpty()
                        if (gName.isBlank()) continue
                        val docTs = doc.getLong("updatedAt") ?: 0L
                        val prev = byName[gName]
                        if (prev != null && prev.updatedAt > docTs && prev.lat > 1.0 && prev.lng > 1.0) continue
                        byName[gName] = GuardLiveStatus(
                            docId = doc.getString("guardId")?.takeIf { it.isNotBlank() } ?: prev?.docId ?: doc.id,
                            guardName = gName,
                            carPlate = doc.getString("carPlate") ?: prev?.carPlate.orEmpty(),
                            isOnline = doc.getBoolean("isOnline") ?: prev?.isOnline ?: false,
                            isOnDuty = prev?.isOnDuty ?: true,
                            serviceDistricts = prev?.serviceDistricts ?: listOf("부산 전체"),
                            lat = doc.getDouble("lat") ?: prev?.lat ?: 0.0,
                            lng = doc.getDouble("lng") ?: prev?.lng ?: 0.0,
                            updatedAt = maxOf(docTs, prev?.updatedAt ?: 0L)
                        )
                    }
                    emit()
                }
            registrations.add(regLive)
        } catch (e: Exception) {
            Log.e(TAG, "listenToAllGuardLiveStatuses exception: ${e.message}")
        }
        return registrations
    }

    /**
     * 📅 4. 배차 수락 전 보호자 예약 정보(시간/병원/픽업주소/요청메모/예상거리) 실시간 수정
     */
    fun updateOrderBeforeDispatch(
        context: Context,
        booking: BookingItem,
        newTime: String,
        newHospitalName: String,
        newPickupAddress: String,
        newSymptomNote: String,
        newEstimatedRoundTripKm: Double? = null,
        newDistanceSurcharge: Int? = null,
        onComplete: ((Boolean, String) -> Unit)? = null
    ) {
        try {
            val now = System.currentTimeMillis()
            val resolvedKm = newEstimatedRoundTripKm ?: booking.estimatedRoundTripKm
            val resolvedSurcharge = newDistanceSurcharge ?: booking.distanceSurcharge
            val updatedBooking = booking.copy(
                time = newTime.trim(),
                hospitalName = newHospitalName.trim().take(120),
                pickupAddress = newPickupAddress.trim().take(240),
                symptomNote = newSymptomNote.trim().take(1000),
                estimatedRoundTripKm = resolvedKm,
                distanceSurcharge = resolvedSurcharge
            )
            val updates = hashMapOf<String, Any>(
                "time" to updatedBooking.time,
                "hospitalName" to updatedBooking.hospitalName,
                "pickupAddress" to updatedBooking.pickupAddress,
                "symptomNote" to updatedBooking.symptomNote,
                "updatedAt" to now
            )
            FirebaseSyncManager.ensureFirebaseAuthSession {
                firestore.collection(ORDERS_COLLECTION)
                    .document(booking.id)
                    .set(updates, SetOptions.merge())
                    .addOnSuccessListener {
                        FirebaseSyncManager.syncPublicTrackingSnapshot(
                            booking = updatedBooking,
                            preserveExistingOwner = true
                        )
                        try {
                            com.baldong.app.widget.BaldongAppWidgetProvider.updateAllWidgets(context)
                        } catch (_: Exception) {}
                        onComplete?.invoke(true, "✏️ 예약 정보가 실시간으로 수정되었습니다.")
                    }
                    .addOnFailureListener { e ->
                        Log.e(TAG, "updateOrderBeforeDispatch error: ${e.message}")
                        onComplete?.invoke(false, "서버 수정 실패: ${e.localizedMessage ?: "네트워크를 확인해 주세요."}")
                    }
            }
        } catch (e: Exception) {
            Log.e(TAG, "updateOrderBeforeDispatch exception: ${e.message}")
            onComplete?.invoke(false, "예약 수정 중 오류가 발생했습니다.")
        }
    }

    /**
     * 💬 8. 진행 중인 주문별 1:1 안심톡 메시지 실시간 감시 (안 읽은 메시지 배지 & 인앱 배너용)
     */
    fun listenToMultipleOrderChats(
        orderIds: List<String>,
        onOrderChatChanged: (orderId: String, messages: List<ChatMessage>) -> Unit
    ): List<ListenerRegistration> {
        val regs = mutableListOf<ListenerRegistration>()
        orderIds.distinct().take(10).forEach { orderId ->
            if (orderId.isBlank()) return@forEach
            try {
                val reg = firestore.collection(ORDERS_COLLECTION)
                    .document(orderId)
                    .collection("chats")
                    .orderBy("createdAt")
                    .addSnapshotListener { snapshot, error ->
                        if (error != null || snapshot == null) return@addSnapshotListener
                        val msgs = snapshot.documents.mapNotNull { doc ->
                            try {
                                ChatMessage(
                                    id = doc.getString("id") ?: doc.id,
                                    senderName = doc.getString("senderName") ?: "발자국동행",
                                    isDriver = doc.getBoolean("isDriver") ?: false,
                                    messageText = doc.getString("messageText") ?: "",
                                    timestamp = doc.getString("timestamp") ?: "",
                                    photoUri = doc.getString("photoUri")?.takeIf { it.isNotBlank() }
                                )
                            } catch (_: Exception) {
                                null
                            }
                        }
                        onOrderChatChanged(orderId, msgs)
                    }
                regs.add(reg)
            } catch (e: Exception) {
                Log.w(TAG, "listenToMultipleOrderChats($orderId) error: ${e.message}")
            }
        }
        return regs
    }

    /**
     * ⚖️ 7. 반려동물 체중 기록 Firestore 백업/복원 (users/{userId} 확장 필드 활용)
     */
    fun syncWeightRecordsToCloud(userId: String, jsonValue: String) {
        FirebaseSyncManager.syncUserExtendedDataToCloud(userId, "pet_weight_records_json", jsonValue)
    }

    fun restoreWeightRecordsFromCloud(
        context: Context,
        userId: String,
        onRestored: ((String) -> Unit)? = null
    ) {
        try {
            if (userId.isBlank()) return
            firestore.collection(USERS_COLLECTION)
                .document(userId.trim())
                .get()
                .addOnSuccessListener { doc ->
                    val cloudVal = doc?.getString("pet_weight_records_json")
                    val cloudTs = doc?.getLong("pet_weight_records_json_ts") ?: 0L
                    if (!cloudVal.isNullOrBlank()) {
                        val prefs = context.getSharedPreferences("BaljagukAppDiskPrefs", Context.MODE_PRIVATE)
                        val localTs = prefs.getLong("pet_weight_records_json_ts", 0L)
                        val localVal = prefs.getString("pet_weight_records_json", null)
                        if (localVal == null || cloudTs > localTs) {
                            prefs.edit()
                                .putString("pet_weight_records_json", cloudVal)
                                .putLong("pet_weight_records_json_ts", cloudTs)
                                .apply()
                            onRestored?.invoke(cloudVal)
                        }
                    }
                }
        } catch (e: Exception) {
            Log.w(TAG, "restoreWeightRecordsFromCloud error: ${e.message}")
        }
    }
}
