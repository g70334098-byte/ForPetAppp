package com.baldong.app.domain

import com.baldong.app.data.model.HospitalInfo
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

    data class RoundTripEstimate(
        val oneWayRoadKm: Double,
        val roundTripRoadKm: Double,
        val excessKm: Double,
        val distanceSurcharge: Int,
        val estimatedOneWayMinutes: Int,
        val isExactAddress: Boolean,
        val isRealNavi: Boolean = false,
        val sourceLabel: String = "예상 주행거리 기준",
        val estimatedRoundTripToll: Int = 0
    )

    const val FREE_ROUND_TRIP_KM = 10.0
    const val SURCHARGE_PER_KM = 850
    private const val ROAD_CURVATURE_FACTOR = 1.32

    /**
     * 카카오내비 추천경로 편도 거리(km) 기반 왕복 거리 및 10km 초과 사전 확정 거리요금 계산 (1km당 850원 · 100원 단위 반올림)
     */
    fun calculateFareFromOneWayKm(
        oneWayKmRaw: Double,
        estimatedOneWayMinutes: Int,
        isExactAddress: Boolean = true,
        isRealNavi: Boolean = false,
        sourceLabel: String = "예상 주행거리 기준",
        estimatedRoundTripToll: Int = 0
    ): RoundTripEstimate {
        val safeOneWayRaw = oneWayKmRaw.coerceAtLeast(0.5)
        val oneWayRoadKm = (safeOneWayRaw * 10.0).roundToInt() / 10.0
        val roundTripRoadKm = ((oneWayRoadKm * 2.0) * 10.0).roundToInt() / 10.0
        val excessKm = ((roundTripRoadKm - FREE_ROUND_TRIP_KM).coerceAtLeast(0.0) * 10.0).roundToInt() / 10.0
        val rawSurcharge = excessKm * SURCHARGE_PER_KM
        val roundedSurcharge = if (excessKm <= 0.0) 0 else ((rawSurcharge / 100.0).roundToInt() * 100).coerceAtLeast(100)
        return RoundTripEstimate(
            oneWayRoadKm = oneWayRoadKm,
            roundTripRoadKm = roundTripRoadKm,
            excessKm = excessKm,
            distanceSurcharge = roundedSurcharge,
            estimatedOneWayMinutes = estimatedOneWayMinutes.coerceAtLeast(2),
            isExactAddress = isExactAddress,
            isRealNavi = isRealNavi,
            sourceLabel = sourceLabel,
            estimatedRoundTripToll = estimatedRoundTripToll.coerceAtLeast(0)
        )
    }

    /**
     * 오프라인·폴백용 픽업지 ↔ 병원 예상 왕복 주행거리 및 10km 초과 거리요금 계산 (1km당 850원 · 100원 단위 반올림)
     */
    fun estimateRoundTripDistanceAndFare(
        pickupLat: Double,
        pickupLng: Double,
        hospitalLat: Double,
        hospitalLng: Double,
        isExactAddress: Boolean = true
    ): RoundTripEstimate? {
        val straightKm = calculateDistanceKm(pickupLat, pickupLng, hospitalLat, hospitalLng)
        if (straightKm >= 9000.0) return null
        val oneWayRoadRaw = (straightKm * ROAD_CURVATURE_FACTOR).coerceAtLeast(0.5)
        return calculateFareFromOneWayKm(
            oneWayKmRaw = oneWayRoadRaw,
            estimatedOneWayMinutes = estimateDriveMinutes(straightKm),
            isExactAddress = isExactAddress,
            isRealNavi = false,
            sourceLabel = "예상 주행거리 기준",
            estimatedRoundTripToll = 0
        )
    }

    /**
     * 오프라인·Geocoder 미응답 시 부산 16구 및 양산 권역 대표 좌표 폴백
     */
    fun resolveAddressFallbackLatLng(address: String): Pair<Double, Double>? {
        val a = address.trim()
        if (a.isBlank()) return null
        return when {
            a.contains("명지") -> 35.0942 to 128.9035
            a.contains("신호") || a.contains("녹산") -> 35.0878 to 128.8812
            a.contains("강서구") || a.contains("대저") -> 35.2122 to 128.9806
            a.contains("센텀") || a.contains("우동") -> 35.1690 to 129.1318
            a.contains("좌동") || a.contains("장산") -> 35.1704 to 129.1772
            a.contains("재송") || a.contains("반여") -> 35.1903 to 129.1249
            a.contains("해운대") -> 35.1631 to 129.1636
            a.contains("사송") -> 35.3180 to 129.0645
            a.contains("덕계") || a.contains("서창") || a.contains("평산") || a.contains("소주동") || a.contains("웅상") -> 35.3672 to 129.1528
            a.contains("물금") || a.contains("증산") || a.contains("범어") -> 35.3175 to 129.0138
            a.contains("양산") -> 35.3350 to 129.0372
            a.contains("기장") || a.contains("정관") || a.contains("일광") -> 35.2446 to 129.2223
            a.contains("수영") || a.contains("광안") || a.contains("남천") -> 35.1532 to 129.1186
            a.contains("남구") || a.contains("대연") || a.contains("용호") || a.contains("문현") -> 35.1366 to 129.0844
            a.contains("동래") || a.contains("온천") || a.contains("사직") || a.contains("안락") -> 35.2048 to 129.0837
            a.contains("연제") || a.contains("연산") || a.contains("거제") -> 35.1763 to 129.0798
            a.contains("금정") || a.contains("장전") || a.contains("구서") || a.contains("부곡") -> 35.2430 to 129.0921
            a.contains("부산진") || a.contains("서면") || a.contains("부전") || a.contains("전포") || a.contains("가야") -> 35.1629 to 129.0531
            a.contains("북구") || a.contains("화명") || a.contains("덕천") || a.contains("만덕") -> 35.2116 to 129.0056
            a.contains("사상") || a.contains("괘법") || a.contains("주례") || a.contains("엄궁") -> 35.1526 to 128.9912
            a.contains("사하") || a.contains("하단") || a.contains("괴정") || a.contains("다대") -> 35.1045 to 128.9748
            a.contains("서구") || a.contains("대신") || a.contains("송도") -> 35.0979 to 129.0242
            a.contains("동구") || a.contains("초량") || a.contains("수정") || a.contains("범일") -> 35.1293 to 129.0454
            a.contains("중구") || a.contains("남포") || a.contains("중앙동") -> 35.1060 to 129.0323
            a.contains("영도") -> 35.0912 to 129.0679
            else -> null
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
