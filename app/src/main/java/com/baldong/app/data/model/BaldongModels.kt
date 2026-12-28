package com.baldong.app.data.model

// 🏥 병원 정보 데이터 클래스 (부산/경남 구별 수동 등록 & 진료 시간/주차/진료 과목/부가 서비스 지원)
data class HospitalInfo(
    val name: String,
    val region: String,
    val type: String,
    val address: String,
    val phone: String,
    val targetSpecies: List<String> = listOf("개", "고양이"),
    val departments: List<String> = emptyList(),
    val additionalServices: List<String> = emptyList(),
    val businessHours: String = "",
    val parkingInfo: String = "",
)

// 📱 화면 전환 상태 머신
enum class ScreenState {
    ONBOARDING, TERMS, LOGIN, SIGNUP, MAIN, DRIVER, ADMIN
}

// 🐾 다중 반려동물 프로필 정보 데이터 클래스 (다견/다묘 가정 100% 등록 지원)
data class PetProfile(
    val id: String = System.currentTimeMillis().toString(),
    val imageUriStr: String? = null,
    val species: String = "강아지",
    val name: String = "",
    val ownerRealName: String = "",
    val type: String = "",
    val gender: String = "남아",
    val neutered: Boolean = true,
    val isRegistered: Boolean = false,
    val weight: String = "",
    val hospital: String = "",
    val symptoms: String = "",
    val birthMillis: Long? = null,
    val petTags: String = "",
)

// ⚖️ 반려동물 체중 변화 이력 데이터 클래스
data class WeightRecord(
    val id: String = System.currentTimeMillis().toString(),
    val petName: String,
    val weightKg: Double,
    val dateText: String,
    val note: String = "",
    val recordedAt: Long = System.currentTimeMillis(),
)

fun generateFormattedOrderId(): String {
    val now = java.util.Date()
    val dateStr = java.text.SimpleDateFormat("yyyyMMddHHmmss", java.util.Locale.KOREAN).format(now)
    val suffix = java.util.UUID.randomUUID().toString().replace("-", "").take(4).uppercase(java.util.Locale.US)
    return "$dateStr-$suffix"
}

// 📅 예약 정보 데이터 클래스 (3가지 트림: 긴급 59,000원 / 당일미예약 42,000원 / 예약진료 35,000원)
data class BookingItem(
    val id: String = generateFormattedOrderId(),
    val userId: String = "",
    val userEmail: String = "",
    val serviceTrim: String = "📅 예약 진료 (예약 O)",
    val serviceType: String = "병원 진료 동행",
    val species: String,
    val petName: String,
    val ownerName: String,
    val ownerPhone: String = "",
    val pickupAddress: String = "",
    val hospitalName: String,
    val time: String,
    val status: String = "예약 확정 (배차 완료)",
    val vehicleInfo: String = "발동 케어카 (펫전용차)",
    val symptomNote: String,
    val estimatedPrice: String = "35,000원 (가결제)",
    val waitingPackageHours: Int = 0, // 0: 미선택(기본 30분 무료), 2: 총 2시간 패키지(20,000원), 3: 총 3시간 패키지(35,000원)
    val isCompleted: Boolean = false,
    val doctorNote: String = "",
    val prescription: String = "",
    val receiptImageUri: String? = null,
    val clinicalNoteImageUri: String? = null,
    val prescriptionImageUri: String? = null,
    val bodycamPhotoUri: String? = null,
    val bodycamLiveUrl: String? = null,
    val returnPhotoUri: String? = null,
    val guardRating: Int = 0,
    val guardReview: String = "",
    val protectorGuardRating: Int = 5,
    val protectorGuardReview: String = "",
    val petCareNote: String = "",
    val doorlockPhotoUri: String? = null,
    val encryptedDoorlock: String? = null,
    val doorlockPurged: Boolean = false,
    val usedPoints: Int = 0,
    val couponId: String? = null,
    val multiPetDiscountAmount: Int = 0,
    val selectedPetList: String? = null,
    val familyPhone: String = "",
    val petTags: String = "",
    val vetQuestions: String = "",
    val vetAnswers: String = "",
    val dispatchStatus: String = "배차 대기", // "배차 대기", "배차 수락", "배차 거절"
    val assignedGuardName: String = "",
    val dispatchRejectReason: String = "",
    val trackingToken: String = "",
    val pickupPhotoUri: String? = null,
    val extraReceiptImageUris: List<String> = emptyList(),
    val extraPrescriptionImageUris: List<String> = emptyList(),
    val hospitalArrivedAt: Long = 0L,
    val extraWaitingMinutes: Int = 0,
    val isSettled: Boolean = false,
    val settledRequestId: String = "",
    val createdAt: Long = 0L,
    val estimatedRoundTripKm: Double = 0.0,
    val distanceSurcharge: Int = 0,
    val proxyConsentAgreed: Boolean = false,
    val vetFeeApprovalLimit: String = "",
    val proxySignatureDataUrl: String = "",
    val proxySignedAt: Long = 0L,
    val pickupSafetyChecklist: String = "",
    val pickupSafetyNote: String = "",
    val pickupSafetyCheckedAt: Long = 0L,
    val doorlockLiabilityAgreed: Boolean = false,
    val doorlockSignatureDataUrl: String = "",
    val doorlockSignedAt: Long = 0L,
    val extraFeeAmount: Int = 0,
    val extraFeeReason: String = "",
    val extraFeePaid: Boolean = false,
    val extraFeePaymentKey: String = "",
    val extraFeePaidAt: Long = 0L,
)

// 💬 1:1 안심 톡 메시지 데이터 클래스
data class ChatMessage(
    val id: String = System.currentTimeMillis().toString(),
    val senderName: String,
    val isDriver: Boolean,
    val messageText: String,
    val timestamp: String,
    val photoUri: String? = null,
)

// 💊 일일 복약 알리미 항목
data class MedicationItem(
    val id: String = System.currentTimeMillis().toString(),
    val name: String,
    val time: String,
    val dosage: String,
    val note: String = "",
    var isTaken: Boolean = false,
)

// 💉 연간 예방접종 캘린더 항목
data class VaccineScheduleItem(
    val id: String = System.currentTimeMillis().toString(),
    val vaccineName: String,
    val targetDate: String,
    val cycle: String,
    val dDay: Int,
    val description: String,
    val isCompleted: Boolean = false,
)

// 🎟️ 할인 쿠폰 모델
data class CouponItem(
    val id: String = System.currentTimeMillis().toString(),
    val title: String,
    val discountAmount: Int,
    val minOrderAmount: Int = 30000,
    val validUntil: String = "2027.12.31",
    val isUsed: Boolean = false,
)

// 📊 반려동물 의료 가계부 항목 모델
data class PetExpenseItem(
    val id: String = System.currentTimeMillis().toString(),
    val title: String,
    val category: String = "🏥 병원 진료비",
    val amount: Int,
    val dateText: String,
    val hospitalOrStore: String,
    val receiptUriStr: String? = null,
    val note: String = ""
)

// ⚡ 1초 재예약 & 투약·예방접종 캘린더 원터치 동행 예약 자동 입력 모델
data class QuickBookingPrefill(
    val id: Long = System.currentTimeMillis(),
    val hospitalName: String = "",
    val pickupAddress: String = "",
    val pickupDetailAddress: String = "",
    val symptomNote: String = "",
    val bookingTime: String = "",
    val trimType: String = "📅 예약 진료 (예약 O)",
    val bannerMessage: String = ""
)
