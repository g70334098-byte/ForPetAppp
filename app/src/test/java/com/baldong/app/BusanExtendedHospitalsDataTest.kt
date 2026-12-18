package com.baldong.app

import com.baldong.app.data.BusanExtendedHospitalsData
import com.baldong.app.domain.BookingScheduleValidator
import com.baldong.app.domain.BookingScheduleValidator.ScheduleSeverity
import com.baldong.app.domain.HospitalDistanceEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BusanExtendedHospitalsDataTest {

    @Test
    fun `신규 확장 부산 동물병원 72곳이 중복 없이 등록되고 모두 주차가능 및 부산 좌표 범위 내인지 검증`() {
        val list = BusanExtendedHospitalsData.hospitals
        assertEquals(72, list.size)

        val normalizedNames = list.map { it.name.replace(" ", "").lowercase() }
        assertEquals("중복 병원명 없음", list.size, normalizedNames.toSet().size)

        list.forEach { h ->
            assertTrue("지역은 부산으로 시작해야 함: ${h.name}", h.region.startsWith("부산 "))
            assertTrue("지번주소 필수: ${h.name}", h.address.startsWith("부산 "))
            assertTrue("주차안내 필수: ${h.name}", h.parkingInfo.isNotBlank())
            assertTrue(
                "주차가능 필터 통과 필수: ${h.name}",
                HospitalDistanceEngine.matchesFilter(h, HospitalDistanceEngine.HospitalFilter.PARKING)
            )
            assertTrue("운영시간 필수: ${h.name}", h.businessHours.isNotBlank())

            val coords = BusanExtendedHospitalsData.findLatLng(h.name)
            assertNotNull("GPS 좌표 매핑 필수: ${h.name}", coords)
            val (lat, lng) = coords!!
            assertTrue("부산 위도 범위(35.0~35.35): ${h.name} ($lat)", lat in 35.0..35.35)
            assertTrue("부산 경도 범위(128.8~129.3): ${h.name} ($lng)", lng in 128.8..129.3)
        }
    }

    @Test
    fun `신규 72개 병원 운영시간이 BookingScheduleValidator에서 요일별로 오류 없이 파싱되는지 검증`() {
        val sampleDates = listOf(
            "2026-12-21", // 월
            "2026-12-22", // 화
            "2026-12-23", // 수
            "2026-12-24", // 목
            "2026-12-25", // 금
            "2026-12-26", // 토
            "2026-12-27"  // 일
        ).map { BookingScheduleValidator.buildDateOptionFromYmd(it)!! }

        BusanExtendedHospitalsData.hospitals.forEach { h ->
            sampleDates.forEach { dateOpt ->
                val result = BookingScheduleValidator.validateHospitalHours(
                    hospitalName = h.name,
                    businessHours = h.businessHours,
                    additionalServices = h.additionalServices,
                    dateOption = dateOpt,
                    selectedTimeSlot = "오전 11:00"
                )
                assertTrue("제목 비어있지 않음: ${h.name}", result.title.isNotBlank())
            }
        }

        // 대표 케이스 검증: 일요일 휴무 병원(성경완) vs 24시 연중무휴(온동물의료센터) vs 수목 휴무(하이동물병원)
        val sunday = BookingScheduleValidator.buildDateOptionFromYmd("2026-12-27")!!
        val wednesday = BookingScheduleValidator.buildDateOptionFromYmd("2026-12-23")!!

        val sung = BusanExtendedHospitalsData.hospitals.first { it.name == "성경완동물병원" }
        assertEquals(
            ScheduleSeverity.BLOCKED,
            BookingScheduleValidator.validateHospitalHours(sung.name, sung.businessHours, sung.additionalServices, sunday, "오전 11:00").severity
        )

        val on24 = BusanExtendedHospitalsData.hospitals.first { it.name == "24시 온동물의료센터" }
        assertEquals(
            ScheduleSeverity.OK,
            BookingScheduleValidator.validateHospitalHours(on24.name, on24.businessHours, on24.additionalServices, sunday, "오전 11:00").severity
        )

        val hi = BusanExtendedHospitalsData.hospitals.first { it.name == "하이동물병원" }
        assertEquals(
            ScheduleSeverity.BLOCKED,
            BookingScheduleValidator.validateHospitalHours(hi.name, hi.businessHours, hi.additionalServices, wednesday, "오전 11:00").severity
        )
        assertEquals(
            ScheduleSeverity.OK,
            BookingScheduleValidator.validateHospitalHours(hi.name, hi.businessHours, hi.additionalServices, sunday, "오전 11:00").severity
        )

        val manbak = BusanExtendedHospitalsData.hospitals.first { it.name == "만박동물병원" }
        assertTrue("만박동물병원 의령주차장 유료 기계식 안내 포함", manbak.parkingInfo.contains("의령주차장") && manbak.parkingInfo.contains("기계식"))
        assertEquals(
            ScheduleSeverity.OK,
            BookingScheduleValidator.validateHospitalHours(manbak.name, manbak.businessHours, manbak.additionalServices, sunday, "오전 11:00").severity
        )

        // 전화번호 미기재 0건 검증 및 광안동물병원 보완 검증
        val missingPhoneHospitals = BusanExtendedHospitalsData.hospitals.filter {
            it.phone.isBlank() || it.phone.contains("유선 확인 필요")
        }
        assertTrue("전화번호 미기재 병원 0건이어야 함: ${missingPhoneHospitals.map { it.name }}", missingPhoneHospitals.isEmpty())

        val gwangan = BusanExtendedHospitalsData.hospitals.first { it.name == "광안동물병원" }
        assertEquals("051-751-7829", gwangan.phone)
        assertEquals(
            ScheduleSeverity.BLOCKED,
            BookingScheduleValidator.validateHospitalHours(gwangan.name, gwangan.businessHours, gwangan.additionalServices, sunday, "오전 11:00").severity
        )
        assertEquals(
            ScheduleSeverity.OK,
            BookingScheduleValidator.validateHospitalHours(gwangan.name, gwangan.businessHours, gwangan.additionalServices, wednesday, "오전 11:00").severity
        )
    }

    @Test
    fun `다중 가드(1·2·3호차) 실시간 GPS에서 1호차만 레거시 문서를 미러링하는지 검증`() {
        assertTrue(com.baldong.app.data.firebase.FirebaseSyncManager.isPrimaryGuard1("guard1", "박찬헌 가드"))
        assertTrue(com.baldong.app.data.firebase.FirebaseSyncManager.isPrimaryGuard1("guard_1", "케어가드 1호"))
        assertTrue(com.baldong.app.data.firebase.FirebaseSyncManager.isPrimaryGuard1("driver", "박찬헌 가드"))
        assertTrue(!com.baldong.app.data.firebase.FirebaseSyncManager.isPrimaryGuard1("guard2", "김민수 가드"))
        assertTrue(!com.baldong.app.data.firebase.FirebaseSyncManager.isPrimaryGuard1("guard3", "이지은 가드"))
        assertTrue(!com.baldong.app.data.firebase.FirebaseSyncManager.isPrimaryGuard1("guard4", "신규 가드"))
    }
}
