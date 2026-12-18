package com.baldong.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baldong.app.domain.BookingScheduleValidator
import com.baldong.app.domain.BookingScheduleValidator.BookingDateOption
import com.baldong.app.domain.BookingScheduleValidator.HospitalHoursResult
import com.baldong.app.domain.BookingScheduleValidator.ScheduleSeverity
import com.baldong.app.domain.BookingScheduleValidator.SlotCapacityResult
import java.util.Calendar

/**
 * 📅 예약 날짜 선택 가로 칩 바 (오늘 ~ +13일)
 * 선택된 병원의 휴무일에 해당하는 날짜는 '휴무' 뱃지를 미리 표시합니다.
 */
@Composable
fun BookingDateChipRow(
    dateOptions: List<BookingDateOption>,
    selectedYmd: String,
    hospitalName: String = "",
    hospitalBusinessHours: String = "",
    hospitalTags: List<String> = emptyList(),
    onSelectDate: (BookingDateOption) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "📅 동행 예약 날짜 선택",
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = Color(0xFF0F172A)
        )
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(dateOptions, key = { it.ymd }) { opt ->
                val isSelected = opt.ymd == selectedYmd
                val isSunday = opt.dayOfWeek == Calendar.SUNDAY
                val isSaturday = opt.dayOfWeek == Calendar.SATURDAY
                val isHospitalClosedOnDay = if (hospitalBusinessHours.isNotBlank()) {
                    val check = BookingScheduleValidator.validateHospitalHours(
                        hospitalName = hospitalName,
                        businessHours = hospitalBusinessHours,
                        additionalServices = hospitalTags,
                        dateOption = opt,
                        selectedTimeSlot = "오전 11:00"
                    )
                    check.severity == ScheduleSeverity.BLOCKED && check.title.contains("휴무")
                } else {
                    false
                }

                val bgColor = when {
                    isSelected && isHospitalClosedOnDay -> Color(0xFFDC2626)
                    isSelected -> Color(0xFF0284C7)
                    isHospitalClosedOnDay -> Color(0xFFFEF2F2)
                    else -> Color(0xFFF8FAFC)
                }
                val borderColor = when {
                    isSelected && isHospitalClosedOnDay -> Color(0xFFB91C1C)
                    isSelected -> Color(0xFF0284C7)
                    isHospitalClosedOnDay -> Color(0xFFFECACA)
                    else -> Color(0xFFE2E8F0)
                }
                val textColor = when {
                    isSelected -> Color.White
                    isHospitalClosedOnDay -> Color(0xFFB91C1C)
                    isSunday -> Color(0xFFDC2626)
                    isSaturday -> Color(0xFF2563EB)
                    else -> Color(0xFF334155)
                }

                Surface(
                    modifier = Modifier.clickable { onSelectDate(opt) },
                    shape = RoundedCornerShape(10.dp),
                    color = bgColor,
                    border = BorderStroke(1.dp, borderColor)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = opt.shortLabel,
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = textColor,
                            softWrap = false,
                            maxLines = 1
                        )
                        if (isHospitalClosedOnDay) {
                            Text(
                                text = "휴무",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color(0xFFFEE2E2) else Color(0xFFDC2626),
                                softWrap = false,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * ⏰ 예약 수정 다이얼로그용 시간 슬롯 가로 칩 선택기 (09:00 ~ 18:30)
 */
@Composable
fun BookingTimeSlotChipRow(
    selectedTimeSlot: String,
    onSelectTimeSlot: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "🚙 가드 픽업 희망 시각 (선택: $selectedTimeSlot)",
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = Color(0xFF0F172A)
        )
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(BookingScheduleValidator.BOOKING_TIME_SLOTS, key = { it }) { slot ->
                val isSelected = slot == selectedTimeSlot
                Surface(
                    modifier = Modifier.clickable { onSelectTimeSlot(slot) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSelected) Color(0xFF0284C7) else Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, if (isSelected) Color(0xFF0284C7) else Color(0xFFE2E8F0))
                ) {
                    Text(
                        text = slot,
                        fontSize = 11.5.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) Color.White else Color(0xFF334155),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        softWrap = false,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * 🚨 병원 휴무/점심/접수마감 + 동시간대 배차 정원 통합 자동 검증 배너
 */
@Composable
fun ScheduleValidationBanner(
    hoursResult: HospitalHoursResult,
    slotResult: SlotCapacityResult,
    onPickSuggestedSlot: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // 1) 병원 영업시간 / 휴무일 / 점심시간 / 접수마감 카드
        val (hBg, hBorder, hTitleColor, hBodyColor) = when (hoursResult.severity) {
            ScheduleSeverity.BLOCKED -> QuadColors(
                Color(0xFFFEF2F2), Color(0xFFFCA5A5), Color(0xFFB91C1C), Color(0xFF7F1D1D)
            )
            ScheduleSeverity.WARNING -> QuadColors(
                Color(0xFFFFFBEB), Color(0xFFFCD34D), Color(0xFFB45309), Color(0xFF78350F)
            )
            ScheduleSeverity.OK -> QuadColors(
                Color(0xFFF0FDF4), Color(0xFF86EFAC), Color(0xFF15803D), Color(0xFF166534)
            )
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = hBg,
            border = BorderStroke(1.dp, hBorder)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = hoursResult.title,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = hTitleColor
                )
                Text(
                    text = hoursResult.detail,
                    fontSize = 10.5.sp,
                    color = hBodyColor,
                    lineHeight = 14.5.sp
                )
                if (hoursResult.matchedRuleText.isNotBlank() && hoursResult.severity != ScheduleSeverity.OK) {
                    Text(
                        text = "기준: ${hoursResult.matchedRuleText}",
                        fontSize = 10.sp,
                        color = hBodyColor.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 2) 동시간대 가드 배차 정원(마감) 자동 체크 카드
        val (sBg, sBorder, sTitleColor, sBodyColor) = when (slotResult.severity) {
            ScheduleSeverity.BLOCKED -> QuadColors(
                Color(0xFFFEF2F2), Color(0xFFFCA5A5), Color(0xFFB91C1C), Color(0xFF7F1D1D)
            )
            ScheduleSeverity.WARNING -> QuadColors(
                Color(0xFFFFFBEB), Color(0xFFFCD34D), Color(0xFFB45309), Color(0xFF78350F)
            )
            ScheduleSeverity.OK -> QuadColors(
                Color(0xFFF0F9FF), Color(0xFFBAE6FD), Color(0xFF0369A1), Color(0xFF0C4A6E)
            )
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = sBg,
            border = BorderStroke(1.dp, sBorder)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = slotResult.title,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = sTitleColor,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${slotResult.occupiedCount}/${slotResult.maxCapacity}건",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = sTitleColor,
                        softWrap = false
                    )
                }
                Text(
                    text = slotResult.detail,
                    fontSize = 10.5.sp,
                    color = sBodyColor,
                    lineHeight = 14.5.sp
                )
                if (slotResult.suggestedSlots.isNotEmpty() && slotResult.severity == ScheduleSeverity.BLOCKED) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "추천 빈 시간:",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = sTitleColor,
                            softWrap = false
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            items(slotResult.suggestedSlots, key = { it }) { altSlot ->
                                Surface(
                                    modifier = Modifier.clickable { onPickSuggestedSlot(altSlot) },
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, Color(0xFF0284C7))
                                ) {
                                    Text(
                                        text = "$altSlot 선택",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0284C7),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class QuadColors(
    val bg: Color,
    val border: Color,
    val title: Color,
    val body: Color
)
