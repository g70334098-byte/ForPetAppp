package com.baldong.app

import com.baldong.app.data.firebase.RemoteHospitalRecord
import com.baldong.app.data.firebase.RemoteHospitalSyncManager
import com.baldong.app.data.model.BookingItem
import com.baldong.app.data.model.HospitalInfo
import com.baldong.app.ui.components.TransparentReceiptFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteHospitalAndReceiptTest {

    @Test
    fun mergeRemoteHospitals_overridesExisting_prependsNew_andHidesDeleted() {
        val base = listOf(
            HospitalInfo(
                name = "부산 24시 동행동물의료센터",
                region = "부산 북구",
                type = "24시 응급",
                address = "부산 북구 덕천동 561-2",
                phone = "0507-1481-7599"
            ),
            HospitalInfo(
                name = "폐업 예정 병원",
                region = "부산 사하구",
                type = "주간 진료",
                address = "부산 사하구 하단동 1",
                phone = "051-000-0000"
            )
        )

        val remote = listOf(
            RemoteHospitalRecord(
                id = "hosp_1",
                name = "부산24시동행동물의료센터",
                region = "부산 북구",
                type = "24시 응급",
                address = "부산 북구 덕천동 561-2 (신관)",
                phone = "051-999-7599",
                isDeleted = false
            ),
            RemoteHospitalRecord(
                id = "hosp_del",
                name = "폐업 예정 병원",
                isDeleted = true
            ),
            RemoteHospitalRecord(
                id = "hosp_new",
                name = "신규 원격 제휴병원",
                region = "부산 해운대구",
                type = "고양이 전문",
                address = "부산 해운대구 좌동 100",
                phone = "051-777-8888",
                isDeleted = false
            )
        )

        val merged = RemoteHospitalSyncManager.mergeRemoteHospitals(base, remote)
        assertEquals(2, merged.size)
        assertEquals("신규 원격 제휴병원", merged[0].name)
        assertEquals("051-999-7599", merged[1].phone)
        assertEquals("부산 북구 덕천동 561-2 (신관)", merged[1].address)
        assertFalse(merged.any { it.name == "폐업 예정 병원" })
    }

    @Test
    fun transparentReceipt_includesKakaoNaviDistance_andCompanyPaidTollZero() {
        val booking = BookingItem(
            id = "20261231120000-ABCD",
            serviceTrim = "📅 예약 진료 (예약 O)",
            species = "강아지",
            petName = "초코",
            ownerName = "홍보호자",
            hospitalName = "부산 24시 동행동물의료센터",
            time = "2026.12.31 14:00",
            symptomNote = "정기 검진 | 체중구간(8.1~12kg 중형견): +5,000원",
            estimatedPrice = "62,500원 (결제 완료)",
            estimatedRoundTripKm = 20.0,
            distanceSurcharge = 8500,
            waitingPackageHours = 0,
            multiPetDiscountAmount = 15000,
            usedPoints = 1000,
            couponId = "WELCOME_2026"
        )

        val lines = TransparentReceiptFormatter.buildBreakdownLines(booking)
        assertTrue(lines.any { it.label.contains("카카오내비") && it.value == "+8,500원" })
        assertTrue(lines.any { it.label.contains("통행료") && it.value.contains("0원 (회사 부담)") })
        assertTrue(lines.any { it.label.contains("다견·다묘 동반 추가") && it.value == "+15,000원" })
        assertTrue(lines.any { it.label.contains("체중 구간 추가") && it.value == "+5,000원" })
        assertTrue(lines.any { it.label.contains("포인트") && it.value == "-1,000P" })
        assertTrue(lines.any { it.label.contains("쿠폰") && it.value.contains("적용됨") })
    }
}
