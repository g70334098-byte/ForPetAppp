package com.baldong.app.domain

/**
 * 💰 발자국동행 핵심 요금 정산·포인트·쿠폰·무료 취소 검증 엔진 (순수 비즈니스 로직)
 */
object BookingPricingEngine {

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
