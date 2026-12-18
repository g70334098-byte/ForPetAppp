package com.baldong.app.domain

import com.baldong.app.data.model.BookingItem
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * 🏥 병원 휴무일 · 점심(휴게)시간 · 접수마감 자동 검증 및 동시간대 배차 정원(마감) 검증 엔진
 */
object BookingScheduleValidator {

    const val DEFAULT_SLOT_CAPACITY: Int = 3
    const val SLOT_WINDOW_MINUTES: Int = 60

    val BOOKING_TIME_SLOTS: List<String> = listOf(
        "오전 09:00", "오전 09:30", "오전 10:00", "오전 10:30",
        "오전 11:00", "오전 11:30", "오후 12:00", "오후 12:30",
        "오후 01:00", "오후 01:30", "오후 02:00", "오후 02:30",
        "오후 03:00", "오후 03:30", "오후 04:00", "오후 04:30",
        "오후 05:00", "오후 05:30", "오후 06:00", "오후 06:30"
    )

    enum class ScheduleSeverity {
        OK,
        WARNING,
        BLOCKED
    }

    data class BookingDateOption(
        val dayOffset: Int,
        val ymd: String,
        val shortLabel: String,
        val fullPrefix: String,
        val dayOfWeek: Int, // Calendar.SUNDAY(1) .. Calendar.SATURDAY(7)
        val dayKorean: String,
        val weekOfMonth: Int, // 1..5 (몇 번째 요일인지)
        val isLastWeekdayInMonth: Boolean
    )

    data class HospitalHoursResult(
        val severity: ScheduleSeverity,
        val title: String,
        val detail: String,
        val matchedRuleText: String = ""
    )

    data class SlotCapacityResult(
        val severity: ScheduleSeverity,
        val occupiedCount: Int,
        val maxCapacity: Int,
        val title: String,
        val detail: String,
        val suggestedSlots: List<String> = emptyList()
    )

    private val DAY_CHAR_TO_CAL = mapOf(
        '일' to Calendar.SUNDAY,
        '월' to Calendar.MONDAY,
        '화' to Calendar.TUESDAY,
        '수' to Calendar.WEDNESDAY,
        '목' to Calendar.THURSDAY,
        '금' to Calendar.FRIDAY,
        '토' to Calendar.SATURDAY
    )

    private val DAY_ORDER = listOf(
        Calendar.MONDAY,
        Calendar.TUESDAY,
        Calendar.WEDNESDAY,
        Calendar.THURSDAY,
        Calendar.FRIDAY,
        Calendar.SATURDAY,
        Calendar.SUNDAY
    )

    fun dayOfWeekKorean(calDay: Int): String = when (calDay) {
        Calendar.SUNDAY -> "일"
        Calendar.MONDAY -> "월"
        Calendar.TUESDAY -> "화"
        Calendar.WEDNESDAY -> "수"
        Calendar.THURSDAY -> "목"
        Calendar.FRIDAY -> "금"
        Calendar.SATURDAY -> "토"
        else -> ""
    }

    fun buildUpcomingDateOptions(
        days: Int = 14,
        baseTimeMillis: Long = System.currentTimeMillis()
    ): List<BookingDateOption> {
        val ymdFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val mdFmt = SimpleDateFormat("M/d", Locale.KOREA)
        val list = mutableListOf<BookingDateOption>()
        for (offset in 0 until days.coerceAtLeast(1)) {
            val cal = Calendar.getInstance().apply {
                timeInMillis = baseTimeMillis
                add(Calendar.DAY_OF_YEAR, offset)
            }
            val ymd = ymdFmt.format(cal.time)
            val dow = cal.get(Calendar.DAY_OF_WEEK)
            val dayKr = dayOfWeekKorean(dow)
            val dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
            val nthInMonth = ((dayOfMonth - 1) / 7) + 1
            val maxDayOfMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            val isLast = (dayOfMonth + 7) > maxDayOfMonth

            val shortLabel = when (offset) {
                0 -> "오늘($dayKr)"
                1 -> "내일($dayKr)"
                2 -> "모레($dayKr)"
                else -> "${mdFmt.format(cal.time)}($dayKr)"
            }
            list.add(
                BookingDateOption(
                    dayOffset = offset,
                    ymd = ymd,
                    shortLabel = shortLabel,
                    fullPrefix = "$ymd ($dayKr)",
                    dayOfWeek = dow,
                    dayKorean = dayKr,
                    weekOfMonth = nthInMonth,
                    isLastWeekdayInMonth = isLast
                )
            )
        }
        return list
    }

    fun buildDateOptionFromYmd(ymd: String): BookingDateOption? {
        val m = Regex("""^(20\d{2})-(\d{2})-(\d{2})$""").find(ymd.trim()) ?: return null
        val y = m.groupValues[1].toIntOrNull() ?: return null
        val mo = m.groupValues[2].toIntOrNull() ?: return null
        val dy = m.groupValues[3].toIntOrNull() ?: return null
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, y)
            set(Calendar.MONTH, mo - 1)
            set(Calendar.DAY_OF_MONTH, dy)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val dayKr = dayOfWeekKorean(dow)
        val nth = ((dy - 1) / 7) + 1
        val isLast = (dy + 7) > cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        return BookingDateOption(
            dayOffset = 0,
            ymd = ymd.trim(),
            shortLabel = "$mo/$dy($dayKr)",
            fullPrefix = "${ymd.trim()} ($dayKr)",
            dayOfWeek = dow,
            dayKorean = dayKr,
            weekOfMonth = nth,
            isLastWeekdayInMonth = isLast
        )
    }

    fun formatBookingTimeLabel(dateOption: BookingDateOption, timeSlot: String): String {
        val cleanSlot = timeSlot.trim()
        return "${dateOption.fullPrefix} $cleanSlot"
    }

    fun parseTimeSlotToMinutes(timeText: String): Int? {
        val raw = timeText.trim()
        if (raw.isEmpty()) return null

        // "오전 10:30" / "오후 01:30" / "오후 12:30"
        val amPmMatch = Regex("""(오전|오후)\s*(\d{1,2})\s*[:시]\s*(\d{1,2})?""").find(raw)
        if (amPmMatch != null) {
            val meridiem = amPmMatch.groupValues[1]
            var hour = amPmMatch.groupValues[2].toIntOrNull() ?: return null
            val min = amPmMatch.groupValues[3].toIntOrNull() ?: 0
            if (meridiem == "오후" && hour < 12) hour += 12
            if (meridiem == "오전" && hour == 12) hour = 0
            if (hour in 0..24 && min in 0..59) return hour * 60 + min
        }

        // 24시간제 "14:30", "09:00" (날짜 YYYY-MM-DD 부분은 제외)
        val withoutDate = raw.replace(Regex("""20\d{2}[-./]\d{1,2}[-./]\d{1,2}"""), "")
        val hmMatch = Regex("""(\d{1,2})\s*:\s*(\d{2})""").find(withoutDate)
        if (hmMatch != null) {
            val hour = hmMatch.groupValues[1].toIntOrNull() ?: return null
            val min = hmMatch.groupValues[2].toIntOrNull() ?: return null
            if (hour in 0..24 && min in 0..59) return hour * 60 + min
        }
        return null
    }

    fun extractTimeSlotText(bookingTimeText: String): String {
        val amPm = Regex("""(오전|오후)\s*\d{1,2}:\d{2}""").find(bookingTimeText)
        if (amPm != null) {
            val raw = amPm.value.replace(Regex("""\s+"""), " ")
            // 정규화: "오후 1:30" -> "오후 01:30"
            val parts = raw.split(" ")
            if (parts.size == 2) {
                val hm = parts[1].split(":")
                if (hm.size == 2) {
                    val hh = hm[0].padStart(2, '0')
                    return "${parts[0]} $hh:${hm[1]}"
                }
            }
            return raw
        }
        val mins = parseTimeSlotToMinutes(bookingTimeText) ?: return "오전 10:30"
        val h = mins / 60
        val m = mins % 60
        return if (h < 12) {
            val dispH = if (h == 0) 12 else h
            String.format(Locale.US, "오전 %02d:%02d", dispH, m)
        } else {
            val dispH = if (h == 12) 12 else h - 12
            String.format(Locale.US, "오후 %02d:%02d", dispH, m)
        }
    }

    fun parseDateYmdFromBookingTime(
        timeText: String,
        fallbackCreatedAt: Long = 0L,
        nowMillis: Long = System.currentTimeMillis()
    ): String? {
        val raw = timeText.trim()
        val ymdMatch = Regex("""(20\d{2})[-./](\d{1,2})[-./](\d{1,2})""").find(raw)
        if (ymdMatch != null) {
            val y = ymdMatch.groupValues[1]
            val mo = ymdMatch.groupValues[2].padStart(2, '0')
            val dy = ymdMatch.groupValues[3].padStart(2, '0')
            return "$y-$mo-$dy"
        }
        val ymdFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val base = if (fallbackCreatedAt > 0L) fallbackCreatedAt else nowMillis
        val cal = Calendar.getInstance().apply { timeInMillis = base }
        return when {
            raw.contains("내일") -> {
                cal.add(Calendar.DAY_OF_YEAR, 1)
                ymdFmt.format(cal.time)
            }
            raw.contains("모레") -> {
                cal.add(Calendar.DAY_OF_YEAR, 2)
                ymdFmt.format(cal.time)
            }
            raw.contains("오늘") -> ymdFmt.format(cal.time)
            fallbackCreatedAt > 0L -> ymdFmt.format(Date(fallbackCreatedAt))
            else -> null
        }
    }

    /**
     * 🏥 선택 병원의 영업시간 텍스트(`businessHours`) + 선택 날짜/시각 기반 휴무·점심·접수마감 자동 검증
     */
    fun validateHospitalHours(
        hospitalName: String,
        businessHours: String,
        additionalServices: List<String> = emptyList(),
        dateOption: BookingDateOption,
        selectedTimeSlot: String
    ): HospitalHoursResult {
        val hoursText = businessHours.trim()
        val combinedMeta = (listOf(hoursText) + additionalServices).joinToString("\n")
        if (hoursText.isEmpty()) {
            return HospitalHoursResult(
                severity = ScheduleSeverity.OK,
                title = "진료시간 안내 미등록 병원",
                detail = "예약 전 병원 진료시간 및 점심시간을 확인해 주세요."
            )
        }

        val targetMin = parseTimeSlotToMinutes(selectedTimeSlot)
            ?: return HospitalHoursResult(
                severity = ScheduleSeverity.OK,
                title = "시각 확인",
                detail = "선택하신 시각($selectedTimeSlot)을 확인해 주세요."
            )

        val lines = hoursText.split("\n").map { it.trim() }.filter { it.isNotEmpty() }

        // 1) 정기휴무 / 휴진 라인 우선 검사
        for (line in lines) {
            if (isClosedLineForDate(line, dateOption)) {
                return HospitalHoursResult(
                    severity = ScheduleSeverity.BLOCKED,
                    title = "🚫 ${dateOption.dayKorean}요일 정기휴무 병원",
                    detail = "$hospitalName 은(는) 선택하신 ${dateOption.shortLabel}에 휴진일입니다. 다른 날짜 또는 주변 영업 병원을 선택해 주세요.",
                    matchedRuleText = line
                )
            }
        }

        // 2) 24시간 연중무휴 체크 (특수 예외 요일 라인이 있으면 해당 라인 우선 검사)
        val is24h = combinedMeta.contains("24시간") &&
            (combinedMeta.contains("연중무휴") || combinedMeta.contains("00:00 - 24:00") || combinedMeta.contains("00:00-24:00"))

        val matchedDayLine = findMatchingScheduleLine(lines, dateOption.dayOfWeek)
        if (is24h && matchedDayLine == null) {
            return HospitalHoursResult(
                severity = ScheduleSeverity.OK,
                title = "✅ 24시간 연중무휴 진료 가능",
                detail = "$hospitalName 은(는) 24시간 연중무휴 운영 병원입니다.",
                matchedRuleText = lines.firstOrNull().orEmpty()
            )
        }

        val effectiveLine = matchedDayLine ?: lines.firstOrNull { !it.contains("휴무") && !it.contains("휴진") }
        if (effectiveLine == null) {
            return HospitalHoursResult(
                severity = ScheduleSeverity.OK,
                title = "진료시간 확인",
                detail = hoursText.replace("\n", " · ")
            )
        }

        // 특수 패턴: "금요일 14:30까지 진료 / 접수마감 12:30"
        val untilOnlyMatch = Regex("""(\d{1,2}):(\d{2})\s*까지""").find(effectiveLine)
        if (untilOnlyMatch != null && !effectiveLine.contains("-")) {
            val closeMin = toMinutes(untilOnlyMatch.groupValues[1], untilOnlyMatch.groupValues[2])
            if (targetMin >= closeMin) {
                return HospitalHoursResult(
                    severity = ScheduleSeverity.BLOCKED,
                    title = "⏰ 진료 종료 이후 시각",
                    detail = "${dateOption.dayKorean}요일은 ${untilOnlyMatch.groupValues[1]}:${untilOnlyMatch.groupValues[2]}까지 진료합니다.",
                    matchedRuleText = effectiveLine
                )
            }
        }

        // 3) 메인 영업시간 범위 파싱 (괄호 안 휴게시간 제외하고 먼저 메인 HH:MM - HH:MM 추출)
        val mainPart = effectiveLine.substringBefore("(")
        val mainRange = Regex("""(\d{1,2}):(\d{2})\s*[-~]\s*(\d{1,2}):(\d{2})""").find(mainPart)
        if (mainRange != null) {
            val openMin = toMinutes(mainRange.groupValues[1], mainRange.groupValues[2])
            val closeMin = toMinutes(mainRange.groupValues[3], mainRange.groupValues[4])
            val isFullDay = openMin == 0 && closeMin >= 24 * 60
            if (!isFullDay) {
                if (targetMin < openMin) {
                    return HospitalHoursResult(
                        severity = ScheduleSeverity.BLOCKED,
                        title = "⏰ 병원 진료 시작 전 시각",
                        detail = "$hospitalName ${dateOption.dayKorean}요일 진료 시작은 ${formatMinutes(openMin)}입니다. (${formatMinutes(openMin)}~${formatMinutes(closeMin)})",
                        matchedRuleText = effectiveLine
                    )
                }
                if (targetMin >= closeMin) {
                    return HospitalHoursResult(
                        severity = ScheduleSeverity.BLOCKED,
                        title = "⏰ 병원 진료 마감 이후 시각",
                        detail = "$hospitalName ${dateOption.dayKorean}요일 진료는 ${formatMinutes(closeMin)}에 마감됩니다.",
                        matchedRuleText = effectiveLine
                    )
                }
            }
        }

        // 4) 접수마감 시각 검사 (해당 라인의 괄호 안 마감 시각 또는 전체 공통 마감 시각)
        val cutoffs = extractCutoffMinutes(effectiveLine)
        val lastCutoff = cutoffs.maxOrNull()
        if (lastCutoff != null && targetMin > lastCutoff) {
            return HospitalHoursResult(
                severity = ScheduleSeverity.BLOCKED,
                title = "⏰ 병원 접수마감 이후 시각",
                detail = "$hospitalName ${dateOption.dayKorean}요일 접수 마감은 ${formatMinutes(lastCutoff)}입니다. 더 이른 시간으로 선택해 주세요.",
                matchedRuleText = effectiveLine
            )
        }

        // 5) 점심/휴게시간 검사 (해당 요일에 '점심시간 없음'이면 스킵)
        if (!effectiveLine.contains("점심시간 없음") && !effectiveLine.contains("휴게시간 없음")) {
            val breakRanges = extractBreakRanges(effectiveLine).ifEmpty {
                // 별도 줄에 "☕ 매일 휴게시간 13:00 - 14:00" 형태로 적힌 경우 지원
                lines.filter { it.contains("휴게") || it.contains("점심") }
                    .filter { !it.contains("없음") }
                    .filter { lineMatchesDayOrGeneric(it, dateOption.dayOfWeek) }
                    .flatMap { extractBreakRanges(it) }
            }
            for ((bStart, bEnd) in breakRanges) {
                // 픽업 후 병원 도착(약 +15~20분)까지 고려해 휴게시간과 겹치면 안내
                val estArrival = targetMin + 15
                val hitsBreakDirectly = targetMin in bStart until bEnd
                val arrivesDuringBreak = estArrival in bStart until bEnd
                if (hitsBreakDirectly || arrivesDuringBreak) {
                    return HospitalHoursResult(
                        severity = ScheduleSeverity.WARNING,
                        title = "☕ 병원 점심/휴게시간(${formatMinutes(bStart)}~${formatMinutes(bEnd)}) 주의",
                        detail = "선택하신 시각($selectedTimeSlot)이 병원 휴게시간과 겹쳐 원내 대기시간이 길어질 수 있습니다. 가능하면 ${formatMinutes(bEnd)} 이후나 오전 시간대를 권장합니다.",
                        matchedRuleText = effectiveLine
                    )
                }
            }
        }

        // 6) 접수마감 30분 이내 임박 안내
        if (lastCutoff != null && (lastCutoff - targetMin) in 0..30) {
            return HospitalHoursResult(
                severity = ScheduleSeverity.WARNING,
                title = "⚠️ 병원 접수마감 임박 (${formatMinutes(lastCutoff)} 마감)",
                detail = "픽업 이동 시간을 고려하면 접수마감 직전 도착할 수 있습니다. 30분~1시간 앞당겨 예약하시는 것을 권장합니다.",
                matchedRuleText = effectiveLine
            )
        }

        return HospitalHoursResult(
            severity = ScheduleSeverity.OK,
            title = "✅ 선택 일시 병원 정상 진료 가능",
            detail = "${dateOption.shortLabel} $selectedTimeSlot · ${effectiveLine.replace("⏰", "").trim()}",
            matchedRuleText = effectiveLine
        )
    }

    /**
     * 🚐 동시간대(±60분) 배차 정원(마감) 자동 체크 & 빈 시간대 추천
     */
    fun checkSlotCapacity(
        existingBookings: List<BookingItem>,
        targetDateYmd: String,
        targetTimeSlot: String,
        maxCapacity: Int = DEFAULT_SLOT_CAPACITY,
        excludeOrderId: String? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): SlotCapacityResult {
        val cap = maxCapacity.coerceAtLeast(1)
        val targetMin = parseTimeSlotToMinutes(targetTimeSlot)
            ?: return SlotCapacityResult(
                severity = ScheduleSeverity.OK,
                occupiedCount = 0,
                maxCapacity = cap,
                title = "✅ 배차 가능",
                detail = "선택하신 시간대에 가드 배차가 가능합니다."
            )

        val activeSameDateMinutes = existingBookings
            .asSequence()
            .filter { b ->
                if (excludeOrderId != null && b.id == excludeOrderId) return@filter false
                if (b.isCompleted) return@filter false
                val st = b.status
                val ds = b.dispatchStatus
                val isCancelled = st.contains("취소") || st.contains("환불") || ds.contains("취소") || ds.contains("거절")
                if (isCancelled) return@filter false
                val ymd = parseDateYmdFromBookingTime(b.time, b.createdAt, nowMillis)
                ymd == targetDateYmd
            }
            .mapNotNull { parseTimeSlotToMinutes(it.time) }
            .toList()

        val occupied = activeSameDateMinutes.count { abs(it - targetMin) <= SLOT_WINDOW_MINUTES }

        if (occupied >= cap) {
            val suggestions = BOOKING_TIME_SLOTS
                .mapNotNull { slot ->
                    val sm = parseTimeSlotToMinutes(slot) ?: return@mapNotNull null
                    val cnt = activeSameDateMinutes.count { abs(it - sm) <= SLOT_WINDOW_MINUTES }
                    if (cnt < cap) Triple(slot, abs(sm - targetMin), cnt) else null
                }
                .sortedWith(compareBy<Triple<String, Int, Int>> { it.second }.thenBy { it.third })
                .take(3)
                .map { it.first }

            return SlotCapacityResult(
                severity = ScheduleSeverity.BLOCKED,
                occupiedCount = occupied,
                maxCapacity = cap,
                title = "🚨 해당 시간대 가드 배차 마감 ($occupied/${cap}건)",
                detail = if (suggestions.isNotEmpty()) {
                    "동시간대 예약이 마감되었습니다. 아래 추천 빈 시간대를 선택해 주세요."
                } else {
                    "해당 날짜의 동시간대 가드 배차가 모두 마감되었습니다. 다른 날짜를 선택해 주세요."
                },
                suggestedSlots = suggestions
            )
        }

        if (occupied >= cap - 1 && cap >= 2) {
            return SlotCapacityResult(
                severity = ScheduleSeverity.WARNING,
                occupiedCount = occupied,
                maxCapacity = cap,
                title = "⚡ 해당 시간대 배차 마감 임박 (잔여 1자리 · $occupied/${cap}건)",
                detail = "지금 예약하시면 현재 시간대의 마지막 배차 슬롯으로 확정됩니다."
            )
        }

        return SlotCapacityResult(
            severity = ScheduleSeverity.OK,
            occupiedCount = occupied,
            maxCapacity = cap,
            title = "✅ 가드 배차 여유 ($occupied/${cap}건 예약됨)",
            detail = "선택하신 시간대에 빠른 가드 배차가 가능합니다."
        )
    }

    private fun isClosedLineForDate(line: String, dateOption: BookingDateOption): Boolean {
        if (!line.contains("휴무") && !line.contains("휴진")) return false
        if (line.contains("연중무휴")) return false

        // "매월 마지막 월요일 휴진" / "매월 마지막주 수/목"
        if (line.contains("마지막")) {
            val lastPart = line.substringAfter("마지막")
            val lastDays = extractMentionedDays(lastPart)
            if (lastDays.contains(dateOption.dayOfWeek) && dateOption.isLastWeekdayInMonth) {
                return true
            }
        }

        // "매달 2, 4번째 일요일 정기 휴무" / "매월 2,4째 목요일 및 매주 일요일 휴진"
        val nthRegex = Regex("""([1-5](?:\s*,\s*[1-5])*)\s*번?째\s*([월화수목금토일])요일?""")
        var handledNthOnly = false
        for (m in nthRegex.findAll(line)) {
            handledNthOnly = true
            val weeks = m.groupValues[1].split(",").mapNotNull { it.trim().toIntOrNull() }
            val dayChar = m.groupValues[2].firstOrNull()
            val calDay = dayChar?.let { DAY_CHAR_TO_CAL[it] }
            if (calDay == dateOption.dayOfWeek && dateOption.weekOfMonth in weeks) {
                return true
            }
        }

        // 매주/일반 정기휴무 체크 (단, "매달 2,4번째 일요일"만 있는 괄호형 문장은 매주 휴무로 오판하지 않음)
        val cleaned = line
            .replace(Regex("""매[달월]\s*[1-5](?:\s*,\s*[1-5])*\s*번?째\s*[월화수목금토일]요일?"""), "")
            .replace(Regex("""매[달월]\s*마지막주?\s*[월화수목금토일/,\s]+(?:휴무|휴진)?"""), "")

        if (handledNthOnly && !cleaned.contains("매주") && !cleaned.contains("정기휴무") && !cleaned.contains("정기휴진")) {
            return false
        }

        // 영업시간 줄에 "(매달 2, 4번째 일요일 정기 휴무)" 처럼 괄호 안에만 조건부 휴무가 적힌 경우
        if (line.contains("-") && line.contains("(") && !cleaned.substringAfter("(").contains("매주")) {
            return false
        }

        val closedTargetPart = if (cleaned.contains("(") && cleaned.contains("휴무") && cleaned.substringBefore("(").contains("-")) {
            cleaned.substringAfter("(")
        } else {
            cleaned
        }

        val mentionedDays = extractMentionedDays(closedTargetPart)
        return dateOption.dayOfWeek in mentionedDays
    }

    private fun findMatchingScheduleLine(lines: List<String>, dayOfWeek: Int): String? {
        // 1차: 요일이 명시된 정상 영업 라인 우선 매칭 (구체적인 단독 요일 우선)
        val candidates = lines.filter { line ->
            !line.startsWith("🚫") &&
                !line.contains("정기휴무") &&
                !line.contains("정기휴진") &&
                !line.startsWith("☕") &&
                !line.startsWith("⏱") &&
                !line.startsWith("📞")
        }
        var bestLine: String? = null
        var bestSpecificity = Int.MAX_VALUE
        for (line in candidates) {
            val head = line.substringBefore("(")
            val days = extractMentionedDays(head)
            if (dayOfWeek in days && days.size < bestSpecificity) {
                bestSpecificity = days.size
                bestLine = line
            }
        }
        if (bestLine != null) return bestLine

        // 2차: "매일" 또는 "일반 진료" 라인
        return candidates.firstOrNull { it.contains("매일") || it.contains("일반 진료") || it.contains("주말") && (dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY) }
    }

    private fun lineMatchesDayOrGeneric(line: String, dayOfWeek: Int): Boolean {
        val days = extractMentionedDays(line.substringBefore("("))
        return days.isEmpty() || dayOfWeek in days
    }

    internal fun extractMentionedDays(text: String): Set<Int> {
        val result = mutableSetOf<Int>()
        if (text.contains("매일") || text.contains("연중무휴")) {
            result.addAll(DAY_ORDER)
            return result
        }
        if (text.contains("평일")) {
            result.addAll(listOf(Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY))
        }
        if (text.contains("주말")) {
            result.addAll(listOf(Calendar.SATURDAY, Calendar.SUNDAY))
        }

        // 범위 패턴: "월~금", "화~일", "목~토"
        val rangeRegex = Regex("""([월화수목금토일])\s*~\s*([월화수목금토일])""")
        for (m in rangeRegex.findAll(text)) {
            val startDay = DAY_CHAR_TO_CAL[m.groupValues[1][0]] ?: continue
            val endDay = DAY_CHAR_TO_CAL[m.groupValues[2][0]] ?: continue
            val startIdx = DAY_ORDER.indexOf(startDay)
            val endIdx = DAY_ORDER.indexOf(endDay)
            if (startIdx >= 0 && endIdx >= 0) {
                if (startIdx <= endIdx) {
                    for (i in startIdx..endIdx) result.add(DAY_ORDER[i])
                } else {
                    for (i in startIdx until DAY_ORDER.size) result.add(DAY_ORDER[i])
                    for (i in 0..endIdx) result.add(DAY_ORDER[i])
                }
            }
        }

        // 개별 요일 나열 패턴: "월,화,목,금", "수/토", "일요일", "수·토·일", "목:"
        val singleDayRegex = Regex("""(?<![가-힣])([월화수목금토일])(?=요일|[\s,·/:~]|$)""")
        for (m in singleDayRegex.findAll(text)) {
            val ch = m.groupValues[1][0]
            DAY_CHAR_TO_CAL[ch]?.let { result.add(it) }
        }
        return result
    }

    private fun extractBreakRanges(line: String): List<Pair<Int, Int>> {
        val result = mutableListOf<Pair<Int, Int>>()
        val breakSectionRegex = Regex("""(?:휴게|점심)(?:시간)?\s*[: ]?\s*([^/)】]+)""")
        for (m in breakSectionRegex.findAll(line)) {
            val seg = m.groupValues[1]
            val timePairRegex = Regex("""(\d{1,2}):(\d{2})\s*[-~]\s*(\d{1,2}):(\d{2})""")
            for (tm in timePairRegex.findAll(seg)) {
                val start = toMinutes(tm.groupValues[1], tm.groupValues[2])
                val end = toMinutes(tm.groupValues[3], tm.groupValues[4])
                if (end > start) result.add(start to end)
            }
        }
        return result
    }

    private fun extractCutoffMinutes(line: String): List<Int> {
        val result = mutableListOf<Int>()
        val cutoffRegex = Regex("""(?:접수\s*마감|마감)\s*[: ]?\s*([^/)】]+)""")
        for (m in cutoffRegex.findAll(line)) {
            val seg = m.groupValues[1]
            val hmRegex = Regex("""(\d{1,2}):(\d{2})""")
            for (hm in hmRegex.findAll(seg)) {
                result.add(toMinutes(hm.groupValues[1], hm.groupValues[2]))
            }
        }
        return result
    }

    private fun toMinutes(hStr: String, mStr: String): Int {
        val h = hStr.toIntOrNull() ?: 0
        val m = mStr.toIntOrNull() ?: 0
        return h * 60 + m
    }

    private fun formatMinutes(totalMin: Int): String {
        val h = (totalMin / 60).coerceIn(0, 24)
        val m = (totalMin % 60).coerceIn(0, 59)
        return String.format(Locale.US, "%02d:%02d", h, m)
    }
}
