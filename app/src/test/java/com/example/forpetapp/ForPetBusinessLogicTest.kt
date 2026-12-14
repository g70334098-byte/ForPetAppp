package com.example.forpetapp

import com.example.forpetapp.domain.BookingPricingEngine
import com.example.forpetapp.service.CareReminderScheduler
import com.example.forpetapp.ui.payment.TossPaymentsConfig
import com.example.forpetapp.util.AuthSecurityHelper
import org.junit.Assert.*
import org.junit.Test

class ForPetBusinessLogicTest {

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
        assertEquals(33_000, result.basePrice)
        assertEquals(0, result.multiPetAddOn)
        assertEquals(5_000, result.couponDiscount)
        assertEquals(3_000, result.appliedPoints)
        assertEquals(25_000, result.finalPayableAmount)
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
        // 55,000 + (2 * 25,000) + 28,000 - 5,000 = 128,000
        assertEquals(55_000, result.basePrice)
        assertEquals(50_000, result.multiPetAddOn)
        assertEquals(28_000, result.waitingPackagePrice)
        assertEquals(128_000, result.finalPayableAmount)
    }

    @Test
    fun excessivePoints_areClampedAndNeverGoNegative() {
        val result = BookingPricingEngine.calculatePrice(
            serviceTrim = "📅 예약 진료 (예약 O)",
            couponDiscount = 10_000,
            requestedPoints = 999_999,
            availableUserPoints = 500_000
        )
        assertEquals(23_000, result.appliedPoints)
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
}
