package com.baldong.app

import com.baldong.app.data.model.BookingItem
import com.baldong.app.domain.BookingScheduleValidator
import com.baldong.app.domain.BookingScheduleValidator.ScheduleSeverity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookingScheduleValidatorTest {

    @Test
    fun `일요일 정기휴무 병원은 일요일 선택 시 BLOCKED 반환`() {
        val sunday = BookingScheduleValidator.buildDateOptionFromYmd("2026-12-20")!! // 일요일
        val res = BookingScheduleValidator.validateHospitalHours(
            hospitalName = "테스트동물병원",
            businessHours = "⏰ 월~금: 09:30 - 19:00 (휴게 13:00 - 14:00 / 마감 18:30)\n⏰ 토: 09:30 - 15:00\n🚫 일요일 정기휴무 (매주 일요일)",
            dateOption = sunday,
            selectedTimeSlot = "오전 11:00"
        )
        assertEquals(ScheduleSeverity.BLOCKED, res.severity)
        assertTrue(res.title.contains("휴무"))
    }

    @Test
    fun `매달 2 4번째 일요일 휴무 병원은 2번째 일요일은 BLOCKED 1번째 일요일은 OK`() {
        val firstSunday = BookingScheduleValidator.buildDateOptionFromYmd("2026-12-06")!! // 1번째 일요일
        val secondSunday = BookingScheduleValidator.buildDateOptionFromYmd("2026-12-13")!! // 2번째 일요일
        val hours = "⏰ 월~토 10:00 - 19:00\n⏰ 일요일 10:00 - 14:00 (매달 2, 4번째 일요일 정기 휴무)"

        val r1 = BookingScheduleValidator.validateHospitalHours("센텀병원", hours, emptyList(), firstSunday, "오전 11:00")
        val r2 = BookingScheduleValidator.validateHospitalHours("센텀병원", hours, emptyList(), secondSunday, "오전 11:00")

        assertEquals(ScheduleSeverity.OK, r1.severity)
        assertEquals(ScheduleSeverity.BLOCKED, r2.severity)
    }

    @Test
    fun `평일 점심 휴게시간 겹치면 WARNING 토요일 점심시간 없음이면 OK`() {
        val monday = BookingScheduleValidator.buildDateOptionFromYmd("2026-12-21")!! // 월요일
        val saturday = BookingScheduleValidator.buildDateOptionFromYmd("2026-12-19")!! // 토요일
        val hours = "⏰ 월~금 09:00 - 18:30 (휴게 13:00 - 14:00)\n⏰ 토요일 09:00 - 15:00 (점심시간 없음)\n🚫 일요일 정기휴무"

        val monLunch = BookingScheduleValidator.validateHospitalHours("양산병원", hours, emptyList(), monday, "오후 01:00")
        val satLunch = BookingScheduleValidator.validateHospitalHours("양산병원", hours, emptyList(), saturday, "오후 01:00")

        assertEquals(ScheduleSeverity.WARNING, monLunch.severity)
        assertTrue(monLunch.title.contains("휴게시간"))
        assertEquals(ScheduleSeverity.OK, satLunch.severity)
    }

    @Test
    fun `접수마감 이후 시각 선택 시 BLOCKED 반환`() {
        val tuesday = BookingScheduleValidator.buildDateOptionFromYmd("2026-12-22")!!
        val hours = "⏰ 월~금: 10:00 - 19:00 (휴게 13:00 - 14:00 / 접수마감 18:00)"

        val res = BookingScheduleValidator.validateHospitalHours("물금병원", hours, emptyList(), tuesday, "오후 06:30")
        assertEquals(ScheduleSeverity.BLOCKED, res.severity)
        assertTrue(res.title.contains("마감"))
    }

    @Test
    fun `24시간 연중무휴 병원은 일요일에도 정상 진료 OK`() {
        val sunday = BookingScheduleValidator.buildDateOptionFromYmd("2026-12-20")!!
        val hours = "⏰ 매일 00:00 - 24:00 (24시간 연중무휴)"

        val res = BookingScheduleValidator.validateHospitalHours("명지24시온누리", hours, emptyList(), sunday, "오후 06:00")
        assertEquals(ScheduleSeverity.OK, res.severity)
    }

    private fun testBooking(
        id: String,
        time: String,
        status: String = "접수 대기",
        isCompleted: Boolean = false,
        dispatchStatus: String = "대기 중"
    ) = BookingItem(
        id = id,
        species = "강아지",
        petName = "초코",
        ownerName = "홍길동",
        hospitalName = "테스트동물병원",
        symptomNote = "정기검진",
        time = time,
        status = status,
        isCompleted = isCompleted,
        dispatchStatus = dispatchStatus
    )

    @Test
    fun `동시간대 배차 정원 초과 시 BLOCKED 및 추천 빈 시간대 제공 취소건과 자기자신 제외`() {
        val targetDate = "2026-12-21"
        val bookings = listOf(
            testBooking(id = "B1", time = "$targetDate (월) 오전 10:00", status = "배차 확정"),
            testBooking(id = "B2", time = "$targetDate (월) 오전 10:30", status = "접수 대기"),
            testBooking(id = "B3", time = "$targetDate (월) 오전 11:00", status = "접수 대기"),
            testBooking(id = "B4", time = "$targetDate (월) 오전 10:30", status = "취소 완료", dispatchStatus = "예약 취소"),
            testBooking(id = "B5", time = "$targetDate (월) 오전 10:30", isCompleted = true, status = "귀가 완료")
        )

        val full = BookingScheduleValidator.checkSlotCapacity(
            existingBookings = bookings,
            targetDateYmd = targetDate,
            targetTimeSlot = "오전 10:30",
            maxCapacity = 3
        )
        assertEquals(ScheduleSeverity.BLOCKED, full.severity)
        assertEquals(3, full.occupiedCount)
        assertTrue(full.suggestedSlots.isNotEmpty())

        // 본인 예약(B2) 수정 시 자기 자신은 카운트에서 제외 -> 2/3 (WARNING 마감 임박)
        val selfReschedule = BookingScheduleValidator.checkSlotCapacity(
            existingBookings = bookings,
            targetDateYmd = targetDate,
            targetTimeSlot = "오전 10:30",
            maxCapacity = 3,
            excludeOrderId = "B2"
        )
        assertEquals(ScheduleSeverity.WARNING, selfReschedule.severity)
        assertEquals(2, selfReschedule.occupiedCount)
    }
}
