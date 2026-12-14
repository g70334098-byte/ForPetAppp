package com.example.forpetapp.domain

/**
 * 💰 발자국동행 핵심 요금 정산·포인트·쿠폰·무료 취소 검증 엔진 (순수 비즈니스 로직)
 */
object BookingPricingEngine {

    data class PriceBreakdown(
        val basePrice: Int,
        val multiPetAddOn: Int,
        val waitingPackagePrice: Int,
        val couponDiscount: Int,
        val appliedPoints: Int,
        val finalPayableAmount: Int
    )

    fun calculatePrice(
        serviceTrim: String,
        isMultiPet: Boolean = false,
        petCount: Int = 1,
        waitingPackageHours: Int = 0,
        couponDiscount: Int = 0,
        requestedPoints: Int = 0,
        availableUserPoints: Int = requestedPoints
    ): PriceBreakdown {
        val isEmergency = serviceTrim.contains("긴급")
        val isWalkIn = serviceTrim.contains("미예약")

        val singleBase = when {
            isEmergency -> 55_000
            isWalkIn -> 38_500
            else -> 33_000
        }

        val extraPets = if (isMultiPet && petCount >= 2) (petCount - 1) else 0
        val perExtraPet = if (isEmergency) 25_000 else 15_000
        val multiPetAddOn = extraPets * perExtraPet

        val waitingPrice = when (waitingPackageHours) {
            2 -> 28_000
            3 -> 40_000
            else -> 0
        }

        val grossTotal = singleBase + multiPetAddOn + waitingPrice
        val safeCoupon = couponDiscount.coerceIn(0, grossTotal)
        val afterCoupon = (grossTotal - safeCoupon).coerceAtLeast(0)
        val maxUsablePoints = minOf(availableUserPoints.coerceAtLeast(0), afterCoupon)
        val safePoints = requestedPoints.coerceIn(0, maxUsablePoints)
        val finalPayable = (afterCoupon - safePoints).coerceAtLeast(0)

        return PriceBreakdown(
            basePrice = singleBase,
            multiPetAddOn = multiPetAddOn,
            waitingPackagePrice = waitingPrice,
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
        if (dispatchStatus.equals("ACCEPTED", ignoreCase = true)) return false
        val startedKeywords = listOf("출발", "픽업", "도착", "진료", "이동", "귀가", "수락", "배차 확정")
        if (startedKeywords.any { status.contains(it) }) return false
        return status.contains("대기") || status.contains("접수") || status == "예약 확정 (배차 완료)"
    }
}
