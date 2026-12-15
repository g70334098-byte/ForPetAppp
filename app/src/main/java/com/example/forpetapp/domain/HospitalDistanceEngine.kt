package com.example.forpetapp.domain

import com.example.forpetapp.data.model.HospitalInfo
import java.util.Locale
import kotlin.math.*

/**
 * 📍 내 주변 114개 부산·양산 제휴 동물병원 GPS 거리 계산·차량 소요시간·원터치 필터 엔진 (순수 비즈니스 로직)
 */
object HospitalDistanceEngine {

    enum class HospitalFilter(val label: String) {
        ALL("📍 거리순 전체"),
        HOURS_24("🌙 24시 응급"),
        NIGHT("🌆 야간진료"),
        PARKING("🅿️ 주차가능")
    }

    data class HospitalWithDistance(
        val hospital: HospitalInfo,
        val distanceKm: Double,
        val estimatedMinutes: Int,
        val distanceEtaLabel: String
    )

    /**
     * Haversine 공식 기반 두 위경도 좌표 간 직선 거리(km)
     */
    fun calculateDistanceKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        if (lat1 == 0.0 || lng1 == 0.0 || lat2 == 0.0 || lng2 == 0.0) return 9999.0
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2.0) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2.0)
        val c = 2 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        return earthRadiusKm * c
    }

    /**
     * 도심 도로 굴곡 계수(1.32) 및 평균 주행 속도(26km/h) 반영 차량 예상 소요 시간(분)
     */
    fun estimateDriveMinutes(distanceKm: Double): Int {
        if (distanceKm >= 9000.0) return 0
        val roadKm = distanceKm * 1.32
        val rawMinutes = (roadKm / 26.0 * 60.0).roundToInt()
        return rawMinutes.coerceAtLeast(2)
    }

    fun formatDistanceAndEta(distanceKm: Double): String {
        if (distanceKm >= 9000.0) return "거리 확인 중"
        val distText = if (distanceKm < 1.0) {
            "${(distanceKm * 1000.0).roundToInt()}m"
        } else {
            String.format(Locale.US, "%.1fkm", distanceKm)
        }
        val mins = estimateDriveMinutes(distanceKm)
        return "$distText · 차량 약 ${mins}분"
    }

    fun matchesFilter(hospital: HospitalInfo, filter: HospitalFilter): Boolean {
        val combined = "${hospital.name} ${hospital.type} ${hospital.businessHours} ${hospital.parkingInfo} ${hospital.additionalServices.joinToString(" ")}"
        return when (filter) {
            HospitalFilter.ALL -> true
            HospitalFilter.HOURS_24 ->
                combined.contains("24시") || hospital.type.contains("응급")
            HospitalFilter.NIGHT ->
                combined.contains("24시") || combined.contains("23시") || combined.contains("22시") ||
                    combined.contains("21시") || combined.contains("22:00") || combined.contains("23:00") ||
                    combined.contains("21:00") || combined.contains("야간")
            HospitalFilter.PARKING ->
                hospital.parkingInfo.isNotBlank() &&
                    !hospital.parkingInfo.contains("불가") &&
                    (hospital.parkingInfo.contains("주차") || hospital.parkingInfo.contains("완비") || hospital.parkingInfo.contains("가능"))
        }
    }

    fun filterAndSortByDistance(
        hospitals: List<HospitalInfo>,
        userLat: Double,
        userLng: Double,
        filter: HospitalFilter = HospitalFilter.ALL,
        searchQuery: String = "",
        coordProvider: (HospitalInfo) -> Pair<Double, Double>
    ): List<HospitalWithDistance> {
        val q = searchQuery.trim()
        return hospitals
            .asSequence()
            .filter { matchesFilter(it, filter) }
            .filter {
                q.isEmpty() ||
                    it.name.contains(q, ignoreCase = true) ||
                    it.region.contains(q, ignoreCase = true) ||
                    it.address.contains(q, ignoreCase = true) ||
                    it.departments.any { d -> d.contains(q, ignoreCase = true) }
            }
            .map { h ->
                val (lat, lng) = coordProvider(h)
                val dist = calculateDistanceKm(userLat, userLng, lat, lng)
                HospitalWithDistance(
                    hospital = h,
                    distanceKm = dist,
                    estimatedMinutes = estimateDriveMinutes(dist),
                    distanceEtaLabel = formatDistanceAndEta(dist)
                )
            }
            .sortedBy { it.distanceKm }
            .toList()
    }
}
