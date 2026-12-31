package com.baldong.app

import com.baldong.app.data.PetHealthExtrasStore
import com.baldong.app.data.firebase.AdminOpsSyncManager
import com.baldong.app.data.model.BookingItem
import com.baldong.app.data.model.HospitalInfo
import com.baldong.app.domain.BookingPricingEngine
import com.baldong.app.domain.HospitalDistanceEngine
import com.baldong.app.service.CareReminderScheduler
import com.baldong.app.ui.payment.TossPaymentsConfig
import com.baldong.app.util.AuthSecurityHelper
import org.junit.Assert.*
import org.junit.Test

class BaldongBusinessLogicTest {

    @Test
    fun regularBooking_withCouponAndPoints_calculatesExactTotal() {
        val result = BookingPricingEngine.calculatePrice(
            serviceTrim = "📅 예약 진료 (예약 O)",
            isMultiPet = false,
            petCount = 1,
            waitingPackageHours = 0,
            couponDiscount = 5_000,
            requestedPoints = 3_000,
            availableUserPoints = 10_000
        )
        assertEquals(35_000, result.basePrice)
        assertEquals(0, result.multiPetAddOn)
        assertEquals(5_000, result.couponDiscount)
        assertEquals(3_000, result.appliedPoints)
        assertEquals(27_000, result.finalPayableAmount)
    }

    @Test
    fun emergencyMultiPetWithWaitingPackage_calculatesCorrectly() {
        val result = BookingPricingEngine.calculatePrice(
            serviceTrim = "🚨 긴급 진료 (당일 출동)",
            isMultiPet = true,
            petCount = 3,
            waitingPackageHours = 2,
            couponDiscount = 0,
            requestedPoints = 5_000,
            availableUserPoints = 5_000
        )
        // 59,000 + (2 * 25,000) + 20,000 - 5,000 = 124,000
        assertEquals(59_000, result.basePrice)
        assertEquals(50_000, result.multiPetAddOn)
        assertEquals(20_000, result.waitingPackagePrice)
        assertEquals(124_000, result.finalPayableAmount)
    }

    @Test
    fun excessivePoints_areClampedAndNeverGoNegative() {
        val result = BookingPricingEngine.calculatePrice(
            serviceTrim = "📅 예약 진료 (예약 O)",
            couponDiscount = 10_000,
            requestedPoints = 999_999,
            availableUserPoints = 500_000
        )
        assertEquals(25_000, result.appliedPoints)
        assertEquals(0, result.finalPayableAmount)
    }

    @Test
    fun refundPoints_supportsExplicitAndLegacyNoteRegex() {
        assertEquals(4_500, BookingPricingEngine.calculateRefundPoints(4_500, ""))
        assertEquals(
            2_000,
            BookingPricingEngine.calculateRefundPoints(0, "주소 | 💰 포인트 2,000P 차감 결제 적용")
        )
        assertEquals(0, BookingPricingEngine.calculateRefundPoints(0, "일반 메모"))
    }

    @Test
    fun freeCancellation_blockedAfterGuardAcceptsOrDeparts() {
        assertTrue(
            BookingPricingEngine.isFreeCancellationAllowed(
                status = "접수 대기 (AI 배차 완료: 박찬헌 가드)",
                isCompleted = false,
                dispatchStatus = "PENDING"
            )
        )
        assertFalse(
            BookingPricingEngine.isFreeCancellationAllowed(
                status = "접수 대기",
                isCompleted = false,
                dispatchStatus = "ACCEPTED"
            )
        )
        assertFalse(
            BookingPricingEngine.isFreeCancellationAllowed(
                status = "🚙 픽업 출발",
                isCompleted = false,
                dispatchStatus = "PENDING"
            )
        )
        assertFalse(
            BookingPricingEngine.isFreeCancellationAllowed(
                status = "접수 대기",
                isCompleted = true,
                dispatchStatus = "PENDING"
            )
        )
    }

    @Test
    fun authSecurityHelper_verifiesSaltedSha256AndRejectsInvalidPasswords() {
        assertEquals("최지훈 대표님", AuthSecurityHelper.verifyAdmin("k7turbo", "942800"))
        assertEquals("이선하 대표님", AuthSecurityHelper.verifyAdmin("seonha2525", "7521739ee@"))
        assertNull(AuthSecurityHelper.verifyAdmin("k7turbo", "wrong"))
        assertNull(AuthSecurityHelper.verifyAdmin("unknown", "942800"))

        val guard2 = AuthSecurityHelper.verifyGuard("guard2", "942800")
        assertNotNull(guard2)
        assertEquals("김민수 가드", guard2?.name)
        assertNull(AuthSecurityHelper.verifyGuard("guard2", "000000"))

        val resolved = AuthSecurityHelper.resolveGuardForBooking("이지은 가드", null)
        assertEquals("부산 60수 8888", resolved.plateNumber)
    }

    @Test
    fun careReminderTimeParser_handlesKoreanFormatsAccurately() {
        assertEquals(8 to 30, CareReminderScheduler.parseKoreanTime("오전 08:30"))
        assertEquals(19 to 15, CareReminderScheduler.parseKoreanTime("오후 7:15"))
        assertEquals(20 to 0, CareReminderScheduler.parseKoreanTime("저녁 8시"))
        assertEquals(21 to 45, CareReminderScheduler.parseKoreanTime("21:45"))
        assertEquals(8 to 30, CareReminderScheduler.parseKoreanTime("아침 식후"))
    }

    @Test
    fun tossPaymentsConfig_sandboxDetectionAndEasyPayMapping() {
        assertTrue(TossPaymentsConfig.IS_SANDBOX)
        assertEquals("TOSSPAY", TossPaymentsConfig.mapEasyPayProvider("토스페이"))
        assertEquals("KAKAOPAY", TossPaymentsConfig.mapEasyPayProvider("카카오페이"))
        assertEquals("NAVERPAY", TossPaymentsConfig.mapEasyPayProvider("네이버페이"))
        assertNull(TossPaymentsConfig.mapEasyPayProvider("신용카드"))

        val id1 = TossPaymentsConfig.generateOrderId()
        val id2 = TossPaymentsConfig.generateOrderId()
        assertTrue(id1.startsWith("BALDONG_"))
        assertNotEquals(id1, id2)
    }

    @Test
    fun multiPaymentGateway_routesEachOfFourProvidersIndependently() {
        val naver = TossPaymentsConfig.resolveProvider("네이버페이")
        val kakao = TossPaymentsConfig.resolveProvider("카카오페이")
        val toss = TossPaymentsConfig.resolveProvider("토스페이")
        val card = TossPaymentsConfig.resolveProvider("신용/체크카드")

        assertEquals("네이버페이", naver.displayName)
        assertEquals("카카오페이", kakao.displayName)
        assertEquals("토스페이", toss.displayName)
        assertEquals("신용/체크카드", card.displayName)

        assertTrue(TossPaymentsConfig.isProviderSandbox(naver))
        assertTrue(TossPaymentsConfig.isProviderSandbox(kakao))
        assertTrue(TossPaymentsConfig.isProviderSandbox(toss))
        assertTrue(TossPaymentsConfig.isProviderSandbox(card))

        assertTrue(TossPaymentsConfig.generateOrderIdFor(naver).startsWith("NPAY_"))
        assertTrue(TossPaymentsConfig.generateOrderIdFor(kakao).startsWith("KPAY_"))
        assertTrue(TossPaymentsConfig.generateOrderIdFor(toss).startsWith("BALDONG_"))
        assertTrue(TossPaymentsConfig.generateOrderIdFor(card).startsWith("CARD_"))
    }

    @Test
    fun hospitalDistanceEngine_calculatesHaversineSortsNearestAndAppliesFilters() {
        // 부산시청(35.1796, 129.0756) ~ 해운대(35.1631, 129.1636) 약 8.2km
        val km = HospitalDistanceEngine.calculateDistanceKm(35.1796, 129.0756, 35.1631, 129.1636)
        assertTrue(km in 7.0..9.5)
        assertTrue(HospitalDistanceEngine.estimateDriveMinutes(km) >= 15)
        assertTrue(HospitalDistanceEngine.formatDistanceAndEta(0.45).startsWith("450m"))
        assertTrue(HospitalDistanceEngine.formatDistanceAndEta(2.3).startsWith("2.3km"))

        val hospitals = listOf(
            HospitalInfo(
                name = "해운대 24시 응급동물의료센터",
                region = "해운대구",
                type = "24시 응급",
                address = "부산 해운대구",
                phone = "051-000-0001",
                businessHours = "24시 연중무휴",
                parkingInfo = "건물 지하 무료 주차 완비"
            ),
            HospitalInfo(
                name = "연산 일반 동물병원",
                region = "연제구",
                type = "일반 진료",
                address = "부산 연제구",
                phone = "051-000-0002",
                businessHours = "09:00 ~ 19:00",
                parkingInfo = "주차 불가"
            ),
            HospitalInfo(
                name = "서면 야간 동물병원",
                region = "부산진구",
                type = "야간 진료",
                address = "부산 부산진구",
                phone = "051-000-0003",
                businessHours = "10:00 ~ 22:00 야간진료",
                parkingInfo = "전용 주차장 가능"
            )
        )
        val coords = mapOf(
            "해운대 24시 응급동물의료센터" to (35.1631 to 129.1636),
            "연산 일반 동물병원" to (35.1820 to 129.0780),
            "서면 야간 동물병원" to (35.1578 to 129.0595)
        )

        val sortedAll = HospitalDistanceEngine.filterAndSortByDistance(
            hospitals = hospitals,
            userLat = 35.1796,
            userLng = 129.0756,
            filter = HospitalDistanceEngine.HospitalFilter.ALL,
            coordProvider = { coords[it.name] ?: (0.0 to 0.0) }
        )
        assertEquals("연산 일반 동물병원", sortedAll.first().hospital.name)
        assertEquals("해운대 24시 응급동물의료센터", sortedAll.last().hospital.name)

        val only24h = HospitalDistanceEngine.filterAndSortByDistance(
            hospitals = hospitals,
            userLat = 35.1796,
            userLng = 129.0756,
            filter = HospitalDistanceEngine.HospitalFilter.HOURS_24,
            coordProvider = { coords[it.name] ?: (0.0 to 0.0) }
        )
        assertEquals(1, only24h.size)
        assertEquals("해운대 24시 응급동물의료센터", only24h.first().hospital.name)

        val onlyParking = HospitalDistanceEngine.filterAndSortByDistance(
            hospitals = hospitals,
            userLat = 35.1796,
            userLng = 129.0756,
            filter = HospitalDistanceEngine.HospitalFilter.PARKING,
            coordProvider = { coords[it.name] ?: (0.0 to 0.0) }
        )
        assertEquals(2, onlyParking.size)
        assertFalse(onlyParking.any { it.hospital.name.contains("연산") })
    }

    @Test
    fun chatUnreadCounterAndSosAlertStatus_behaveConsistently() {
        assertEquals(0, PetHealthExtrasStore.computeUnreadCount(lastReadCount = 3, currentDriverMsgCount = 3))
        assertEquals(2, PetHealthExtrasStore.computeUnreadCount(lastReadCount = 3, currentDriverMsgCount = 5))
        assertEquals(0, PetHealthExtrasStore.computeUnreadCount(lastReadCount = 6, currentDriverMsgCount = 4))

        val activeSos = AdminOpsSyncManager.GuardSosAlert(id = "sos1", status = "긴급 접수")
        val resolvedSos = AdminOpsSyncManager.GuardSosAlert(id = "sos2", status = "처리 완료")
        assertTrue(activeSos.isActive)
        assertFalse(resolvedSos.isActive)
    }

    @Test
    fun weightSurcharge_coversAllBoundaryTiersContinuously() {
        assertEquals(0, BookingPricingEngine.calculateWeightSurcharge(5.0))
        assertEquals(3_000, BookingPricingEngine.calculateWeightSurcharge(5.1))
        assertEquals(3_000, BookingPricingEngine.calculateWeightSurcharge(8.0))
        assertEquals(5_000, BookingPricingEngine.calculateWeightSurcharge(8.1))
        assertEquals(5_000, BookingPricingEngine.calculateWeightSurcharge(12.0))
        assertEquals(10_000, BookingPricingEngine.calculateWeightSurcharge(12.1))
        assertEquals(10_000, BookingPricingEngine.calculateWeightSurcharge(13.0))

        assertTrue(BookingPricingEngine.weightSurchargeLabel(12.5).contains("12.1kg 이상"))
        assertTrue(BookingPricingEngine.weightSurchargeLabel(9.0).contains("8.1~12.0kg"))
        assertTrue(BookingPricingEngine.weightSurchargeLabel(6.5).contains("5.1~8.0kg"))
    }

    @Test
    fun fullBookingBreakdown_includesBaseMultiPetWaitingWeightCouponAndPoints() {
        val result = BookingPricingEngine.calculatePrice(
            serviceTrim = "🚗 당일 이동 (미예약 이동)",
            isMultiPet = true,
            petCount = 2,
            waitingPackageHours = 3,
            couponDiscount = 5_000,
            requestedPoints = 2_000,
            availableUserPoints = 10_000,
            petWeightKg = 12.5
        )
        // 42,000 + 15,000 + 35,000 + 10,000 = 102,000; -5,000 -2,000 = 95,000
        assertEquals(42_000, result.basePrice)
        assertEquals(15_000, result.multiPetAddOn)
        assertEquals(35_000, result.waitingPackagePrice)
        assertEquals(10_000, result.weightSurcharge)
        assertEquals(102_000, result.grossTotal)
        assertEquals(5_000, result.couponDiscount)
        assertEquals(2_000, result.appliedPoints)
        assertEquals(95_000, result.finalPayableAmount)
    }

    @Test
    fun comboB_waitingIncludedMinutesAndExtraWaitFee_followFairCappedFormula() {
        assertEquals(30, BookingPricingEngine.includedWaitingMinutes(0))
        assertEquals(120, BookingPricingEngine.includedWaitingMinutes(2))
        assertEquals(180, BookingPricingEngine.includedWaitingMinutes(3))

        assertEquals(0, BookingPricingEngine.calculateExtraWaitingFee(0))
        assertEquals(3_000, BookingPricingEngine.calculateExtraWaitingFee(1))
        assertEquals(3_000, BookingPricingEngine.calculateExtraWaitingFee(10))
        assertEquals(6_000, BookingPricingEngine.calculateExtraWaitingFee(11))
        assertEquals(6_000, BookingPricingEngine.calculateExtraWaitingFee(20))
        assertEquals(8_000, BookingPricingEngine.calculateExtraWaitingFee(21))
        assertEquals(8_000, BookingPricingEngine.calculateExtraWaitingFee(30))
        assertEquals(11_000, BookingPricingEngine.calculateExtraWaitingFee(35))
        assertEquals(16_000, BookingPricingEngine.calculateExtraWaitingFee(60))
    }

    @Test
    fun guardNetPayout_applies80PercentBaseAnd90PercentDistanceSurcharge() {
        val shortOrder = BookingItem(
            id = "o_short",
            petName = "초코",
            species = "강아지",
            ownerName = "홍길동",
            hospitalName = "연제동물병원",
            serviceType = "📅 예약 진료",
            time = "2026-12-31 10:00",
            status = "6. 안전 귀가 완료",
            symptomNote = "정기 검진",
            estimatedPrice = "[토스페이] 35,000원",
            distanceSurcharge = 0
        )
        assertEquals(28_000, calculateGuardOrderNetPayout(shortOrder))

        val longOrder = BookingItem(
            id = "o_long",
            petName = "보리",
            species = "강아지",
            ownerName = "김영희",
            hospitalName = "해운대동물병원",
            serviceType = "📅 예약 진료",
            time = "2026-12-31 11:00",
            status = "6. 안전 귀가 완료",
            symptomNote = "예방접종",
            estimatedPrice = "[토스페이] 82,200원",
            distanceSurcharge = 47_200
        )
        // 기본 35,000 * 80% = 28,000 + 거리 47,200 * 90% = 42,480 -> 총 70,480원
        assertEquals(70_480, calculateGuardOrderNetPayout(longOrder))
    }

    @Test
    fun distanceSurcharge_uses850WonPerExcessKmOver10Km() {
        assertEquals(850, HospitalDistanceEngine.SURCHARGE_PER_KM)
        // 부산시청(35.1796, 129.0756) ~ 해운대(35.1631, 129.1636) 왕복 약 21.6km -> 초과 약 11.6km * 850 = 9,860 -> 9,900원
        val est = HospitalDistanceEngine.estimateRoundTripDistanceAndFare(
            pickupLat = 35.1796,
            pickupLng = 129.0756,
            hospitalLat = 35.1631,
            hospitalLng = 129.1636
        )
        assertNotNull(est)
        assertTrue(est!!.excessKm > 10.0)
        assertTrue(est.distanceSurcharge >= 8_500)
        assertEquals(0, est.distanceSurcharge % 100)

        // 카카오내비 추천경로 편도 6.2km -> 왕복 12.4km -> 초과 2.4km * 850원 = 2,040원 -> 100원 반올림 2,000원 사전 확정
        val realEst = HospitalDistanceEngine.calculateFareFromOneWayKm(
            oneWayKmRaw = 6.2,
            estimatedOneWayMinutes = 18,
            isExactAddress = true,
            isRealNavi = true,
            sourceLabel = "카카오내비 추천 경로 기준"
        )
        assertEquals(12.4, realEst.roundTripRoadKm, 0.01)
        assertEquals(2.4, realEst.excessKm, 0.01)
        assertEquals(2_000, realEst.distanceSurcharge)
        assertTrue(realEst.isRealNavi)
    }

    @Test
    fun emergencyDispatchInitialStatus_allowsFreeCancellationBeforeGuardAccepts() {
        assertTrue(
            BookingPricingEngine.isFreeCancellationAllowed(
                status = "🚨 긴급 배차 대기 (최단거리 속응차)",
                isCompleted = false,
                dispatchStatus = "배차 대기"
            )
        )
        assertFalse(
            BookingPricingEngine.isFreeCancellationAllowed(
                status = "🚨 긴급 배차 대기 (최단거리 속응차)",
                isCompleted = false,
                dispatchStatus = "ACCEPTED"
            )
        )
    }
}
