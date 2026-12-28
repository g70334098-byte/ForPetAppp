package com.baldong.app.domain

/**
 * 💰 발자국동행 핵심 요금 정산·포인트·쿠폰·무료 취소 검증 엔진 (순수 비즈니스 로직)
 */
object BookingPricingEngine {

    const val BASE_RESERVED_PRICE = 35_000
    const val BASE_WALKIN_PRICE = 42_000
    const val BASE_EMERGENCY_PRICE = 59_000

    const val BASE_FREE_WAITING_MINUTES = 30
    const val WAITING_PACKAGE_2H_PRICE = 20_000 // 기본 30분 포함 총 2시간(120분) 보장
    const val WAITING_PACKAGE_3H_PRICE = 35_000 // 기본 30분 포함 총 3시간(180분) 보장
    const val EXTRA_WAIT_PER_10_MIN = 3_000
    const val EXTRA_WAIT_PER_30_MIN = 8_000

    data class PriceBreakdown(
        val basePrice: Int,
        val multiPetAddOn: Int,
        val waitingPackagePrice: Int,
        val weightSurcharge: Int = 0,
        val distanceSurcharge: Int = 0,
        val couponDiscount: Int,
        val appliedPoints: Int,
        val finalPayableAmount: Int
    ) {
        val grossTotal: Int
            get() = basePrice + multiPetAddOn + waitingPackagePrice + weightSurcharge + distanceSurcharge
    }

    fun waitingPackagePrice(waitingPackageHours: Int): Int {
        return when (waitingPackageHours) {
            2 -> WAITING_PACKAGE_2H_PRICE
            3 -> WAITING_PACKAGE_3H_PRICE
            else -> 0
        }
    }

    /**
     * 기본 포함 또는 대기 패키지 선택 시 보장되는 총 병원 대기시간(분)
     * - 미선택(0): 기본 30분 무료 포함
     * - 총 2시간 패키지(2): 기본 30분 포함 총 120분 보장
     * - 총 3시간 패키지(3): 기본 30분 포함 총 180분 보장
     */
    fun includedWaitingMinutes(waitingPackageHours: Int): Int {
        return when (waitingPackageHours) {
            2 -> 120
            3 -> 180
            else -> BASE_FREE_WAITING_MINUTES
        }
    }

    /**
     * 보장 대기시간 초과분(분)에 대한 공정 요금 계산
     * - 10분당 3,000원 / 30분당 8,000원 (21~30분 구간은 30분 상한 8,000원 적용)
     */
    fun calculateExtraWaitingFee(overtimeMinutes: Int): Int {
        if (overtimeMinutes <= 0) return 0
        val blocks30 = overtimeMinutes / 30
        val rem = overtimeMinutes % 30
        val remFee = if (rem == 0) 0 else minOf(EXTRA_WAIT_PER_30_MIN, ((rem + 9) / 10) * EXTRA_WAIT_PER_10_MIN)
        return blocks30 * EXTRA_WAIT_PER_30_MIN + remFee
    }

    fun calculateWeightSurcharge(petWeightKg: Double): Int {
        return when {
            petWeightKg <= 5.0 -> 0
            petWeightKg <= 8.0 -> 3_000
            petWeightKg <= 12.0 -> 5_000
            else -> 10_000
        }
    }

    fun weightSurchargeLabel(petWeightKg: Double): String {
        return when {
            petWeightKg <= 5.0 -> "5.0kg 이하 (+0원)"
            petWeightKg <= 8.0 -> "5.1~8.0kg (+3,000원)"
            petWeightKg <= 12.0 -> "8.1~12.0kg (+5,000원)"
            else -> "12.1kg 이상 (+10,000원 중·대형견)"
        }
    }

    fun weightRangeLabel(petWeightKg: Double): String {
        return when {
            petWeightKg <= 5.0 -> "5.0kg 이하"
            petWeightKg <= 8.0 -> "5.1~8.0kg"
            petWeightKg <= 12.0 -> "8.1~12.0kg"
            else -> "12.1kg 이상 · 중·대형견"
        }
    }

    fun calculatePrice(
        serviceTrim: String,
        isMultiPet: Boolean = false,
        petCount: Int = 1,
        waitingPackageHours: Int = 0,
        couponDiscount: Int = 0,
        requestedPoints: Int = 0,
        availableUserPoints: Int = requestedPoints,
        petWeightKg: Double = 4.0,
        distanceSurcharge: Int = 0
    ): PriceBreakdown {
        val isEmergency = serviceTrim.contains("긴급")
        val isWalkIn = serviceTrim.contains("미예약")

        val singleBase = when {
            isEmergency -> BASE_EMERGENCY_PRICE
            isWalkIn -> BASE_WALKIN_PRICE
            else -> BASE_RESERVED_PRICE
        }

        val extraPets = if (isMultiPet && petCount >= 2) (petCount - 1) else 0
        val perExtraPet = if (isEmergency) 25_000 else 15_000
        val multiPetAddOn = extraPets * perExtraPet

        val waitingPrice = waitingPackagePrice(waitingPackageHours)

        val weightSurcharge = calculateWeightSurcharge(petWeightKg)
        val safeDistanceSurcharge = distanceSurcharge.coerceAtLeast(0)
        val grossTotal = singleBase + multiPetAddOn + waitingPrice + weightSurcharge + safeDistanceSurcharge
        val safeCoupon = couponDiscount.coerceIn(0, grossTotal)
        val afterCoupon = (grossTotal - safeCoupon).coerceAtLeast(0)
        val maxUsablePoints = minOf(availableUserPoints.coerceAtLeast(0), afterCoupon)
        val safePoints = requestedPoints.coerceIn(0, maxUsablePoints)
        val finalPayable = (afterCoupon - safePoints).coerceAtLeast(0)

        return PriceBreakdown(
            basePrice = singleBase,
            multiPetAddOn = multiPetAddOn,
            waitingPackagePrice = waitingPrice,
            weightSurcharge = weightSurcharge,
            distanceSurcharge = safeDistanceSurcharge,
            couponDiscount = safeCoupon,
            appliedPoints = safePoints,
            finalPayableAmount = finalPayable
        )
    }

    /**
     * 예약 취소 시 환불해야 할 포인트 계산 (명시적 필드 우선, 레거시 메모 정규식 폴백)
     */
    fun calculateRefundPoints(usedPoints: Int, symptomNote: String): Int {
        if (usedPoints > 0) return usedPoints
        val match = Regex("""포인트\s*([\d,]+)\s*P""").find(symptomNote)
        return match?.groupValues?.getOrNull(1)?.replace(",", "")?.toIntOrNull()?.coerceAtLeast(0) ?: 0
    }

    /**
     * 가드 배차 승낙 전 100% 무료 취소 가능 여부 검증
     */
    fun isFreeCancellationAllowed(
        status: String,
        isCompleted: Boolean,
        dispatchStatus: String = "PENDING"
    ): Boolean {
        if (isCompleted) return false
        if (dispatchStatus.equals("ACCEPTED", ignoreCase = true) ||
            dispatchStatus.equals("CANCELLED", ignoreCase = true) ||
            dispatchStatus.contains("수락") ||
            dispatchStatus.contains("취소")
        ) return false
        if (status.contains("취소") || status.contains("환불")) return false
        val startedKeywords = listOf("출발", "픽업", "도착", "진료", "이동", "귀가", "수락", "배차 확정")
        if (startedKeywords.any { status.contains(it) }) return false
        return status.contains("대기") || status.contains("접수") || status == "예약 확정 (배차 완료)"
    }
}
