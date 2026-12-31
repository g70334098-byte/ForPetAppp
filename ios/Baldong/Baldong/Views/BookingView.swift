import SwiftUI
import UIKit
import Combine
import CoreLocation

// MARK: - 예약 폼 상태 모델 (BookingView 대형 구조체 스택 오버플로우 방지용 참조 모델)
private final class BookingFormModel: ObservableObject {
    struct DateOption: Identifiable {
        let id: Int
        let date: Date
        let chipTitle: String
        let fullLabel: String
        let isWeekend: Bool
    }

    // Step 1 (기본 예약) <-> Step 2 (출입·옵션) <-> Step 3 (서명·결제)
    @Published var bookingStep: Int = 1

    // 3단계 간소화 UI 아코디언/펼침 상태
    @Published var isPetAddressExpanded: Bool = false
    @Published var isMedicalAccordionExpanded: Bool = false
    @Published var isInsuranceAccordionExpanded: Bool = false
    @Published var isCareTagAccordionExpanded: Bool = false
    @Published var showRouteMapPreview: Bool = false

    // 0. 서비스 트림 & 다견·다묘
    @Published var selectedTrim: ServiceTrim = .reserved
    @Published var selectedPetIds: Set<String> = []
    @Published var isMultiPetCombo: Bool = false
    @Published var multiPetCount: Int = 2

    // 1. 반려동물 구분 & 성격 태그
    @Published var species: String = "강아지"
    @Published var petName: String = ""
    @Published var petWeightText: String = "4.5"
    @Published var selectedPetTags: Set<String> = []

    // 2. 보호자 & 픽업 주소 & 펫보험
    @Published var ownerName: String = ""
    @Published var ownerPhone: String = ""
    @Published var familyPhone: String = ""
    @Published var pickupAddress: String = ""
    @Published var detailAddress: String = ""
    @Published var pickupLat: Double = 35.1576
    @Published var pickupLng: Double = 129.0591
    @Published var hasPetInsurance: Bool = false
    @Published var selectedInsuranceCompany: String = "메리츠 펫퍼민트"

    // 3~6-1. 목적 / 진료 과목 / 세부 증상 / 요청사항 / 수의사 질문
    @Published var isCareSelected: Bool = true
    @Published var isMedicineSelected: Bool = false
    @Published var isSurgerySelected: Bool = false
    @Published var selectedDepartment: String = "내과"
    @Published var selectedSymptoms: Set<String> = []
    @Published var customSymptomNote: String = ""
    @Published var vetQuestion: String = ""

    // 7~7.5. 병원 & 14일 날짜 칩 & 픽업/진료 시각 & 대기 패키지
    @Published var selectedHospital: HospitalInfo? = nil
    @Published var selectedDateIndex: Int = 0
    @Published var selectedPickupSlot: String = "오전 10:30"
    @Published var selectedHospitalSlot: String = "오전 11:30"
    @Published var waitingHours: Int = 0 // 0, 2, 3

    // 8. 자택 안심 출입 & 도어락 보안
    @Published var homeEntryType: String = "보호자 자택 상주"
    @Published var lobbyPassword: String = ""
    @Published var isLobbyPasswordVisible: Bool = false
    @Published var doorlockPassword: String = ""
    @Published var isPasswordVisible: Bool = false
    @Published var doorlockLiabilityAgreed: Bool = false
    @Published var doorlockSignatureStrokes: [[CGPoint]] = []
    @Published var doorlockSignatureDataUrl: String = ""
    @Published var doorlockSignedAt: Int64 = 0
    @Published var homeEntryNote: String = ""

    // 8-2. 쿠폰 · 포인트 / Step 3 위임장 & 서명 & 결제수단
    @Published var selectedCouponId: String? = nil
    @Published var usePointsAmount: Int = 0
    @Published var proxyConsentAgreed: Bool = false
    @Published var vetFeeApprovalLimit: String = "10만원 이하 사전 승인 (초과 시 보호자 통화)"
    @Published var signatureStrokes: [[CGPoint]] = []
    @Published var selectedPaymentMethod: String = "토스페이"

    // 시트/모달 상태
    @Published var showHospitalPicker: Bool = false
    @Published var showAddressSearch: Bool = false
    @Published var showPickupTimeSheet: Bool = false
    @Published var showHospitalTimeSheet: Bool = false
    @Published var showExpandedRouteMap: Bool = false
    @Published var showDoorlockAgreementSheet: Bool = false
    @Published var showPaymentGatewaySheet: Bool = false
    @Published var isFinalizingOrder: Bool = false
    @Published var errorAlert: String? = nil

    private var didPrefill: Bool = false
    private let geocoder = CLGeocoder()

    // Android 100% 동일 옵션 리스트 (static으로 분리하여 인스턴스 크기 최소화)
    static let petTagOptions = [
        "겁이 많음 🥺",
        "차 멀미 있음 🤢",
        "간식 좋아함 🦴",
        "낯선 사람 안 짖음 🐶",
        "관절/슬개골 주의 🦵",
        "소리에 예민함 🔊"
    ]

    static let insuranceCompanies = [
        "메리츠 펫퍼민트", "DB손해보험 펫", "KB손해보험 펫",
        "삼성화재 펫", "현대해상 펫", "기타 펫보험"
    ]

    static let departments = [
        "내과", "외과", "안과", "피부과", "치과(스케일링)",
        "정형외과", "수술(마취)", "암센터(종양)", "기타"
    ]

    static let departmentSymptomsMap: [String: [String]] = [
        "내과": ["감기/기침", "구토/토함", "식욕부진", "설사/무른변", "기력저하", "예방접종/항체검사"],
        "외과": ["슬개골 탈구", "다리 절뚝거림", "상처/외상", "통증/비명", "탈장/혹 수술"],
        "안과": ["눈곱/눈물고임", "눈 충혈", "눈 못뜸", "백내장/혼탁", "안구 수술 상담"],
        "피부과": ["가려움증/긁음", "탈모/털빠짐", "피부 발진", "각질/비듬", "알러지 검사"],
        "치과(스케일링)": ["스케일링(치석제거)", "발치(유치/동요치)", "입냄새/구취", "잇몸 출혈/통증", "구강 검진"],
        "정형외과": ["슬개골 탈구 2~3기", "십자인대 파열", "골절 의심", "관절염/보행장애"],
        "수술(마취)": ["중성화 수술 (남아/여아)", "전신마취 사전검사", "스케일링&발치 수술", "종양/혹 제거 수술", "슬개골 교정 수술", "복부/외과 수술"],
        "암센터(종양)": ["종양/혹 정밀 조직검사", "유선종양/복부종양 수술", "항암 치료 & 면역 관리", "CT/초음파 정밀 영상의학", "암 통증 완화 케어"],
        "기타": ["진료 과목 잘 모름 (수의사 상담)", "원인 불명/이상 증세", "전반적 건강이상/종합상담", "병원 도착 후 진단 희망", "행동 이상/기력 쇠약"]
    ]

    static let vetQuestionSuggestions = [
        "평소 먹던 간식/사료를 계속 급여해도 될까요?",
        "산책과 목욕은 언제부터 다시 가능한가요?",
        "처방약 복용 중 주의해야 할 부작용이 있나요?",
        "다음 재진이나 추가 검사가 필요한가요?"
    ]

    static let entryTypes = [
        "보호자 자택 상주",
        "🔑 도어락 비밀번호",
        "📱 스마트키 / 블루투스",
        "📦 경비실 / 열쇠보관함"
    ]

    static let timeSlots = [
        "오전 09:00", "오전 09:30", "오전 10:00", "오전 10:30",
        "오전 11:00", "오전 11:30", "오후 12:00", "오후 12:30",
        "오후 01:00", "오후 01:30", "오후 02:00", "오후 02:30",
        "오후 03:00", "오후 03:30", "오후 04:00", "오후 04:30",
        "오후 05:00", "오후 05:30", "오후 06:00", "오후 06:30"
    ]

    static let vetLimitOptions = [
        "10만원 이하 사전 승인 (초과 시 보호자 통화)",
        "15만원 이하 사전 승인 (초과 시 보호자 통화)",
        "30만원 이하 사전 승인 (초과 시 보호자 통화)",
        "금액 무관 진료 전 반드시 보호자 통화 후 진행"
    ]

    // 14일 날짜 옵션 (Android BookingScheduleValidator 100% 동일 — 폼 생성 시 1회만 생성하여 렌더링 지연 제거)
    let dateOptions: [DateOption] = {
        let cal = Calendar.current
        let today = cal.startOfDay(for: Date())
        return (0..<14).compactMap { offset in
            guard let d = cal.date(byAdding: .day, value: offset, to: today) else { return nil }
            let wd = cal.component(.weekday, from: d)
            let isWknd = (wd == 1 || wd == 7)
            let prefix = offset == 0 ? "오늘 " : (offset == 1 ? "내일 " : "")
            return DateOption(
                id: offset,
                date: d,
                chipTitle: "\(prefix)\(BaldongDateFormatters.monthDayWeekday(d))",
                fullLabel: BaldongDateFormatters.fullDateWeekday(d),
                isWeekend: isWknd
            )
        }
    }()

    var selectedDateOption: DateOption {
        let opts = dateOptions
        return opts.indices.contains(selectedDateIndex) ? opts[selectedDateIndex] : opts[0]
    }

    var formattedBookingDateTime: String {
        "\(selectedDateOption.fullLabel) \(selectedPickupSlot)"
    }

    var petWeightKg: Double {
        let cleaned = petWeightText.replacingOccurrences(of: "kg", with: "").trimmingCharacters(in: .whitespacesAndNewlines)
        return Double(cleaned) ?? 4.5
    }

    var effectivePetCount: Int {
        if isMultiPetCombo { return max(2, multiPetCount) }
        return max(1, selectedPetIds.count)
    }

    @Published var realDistanceEstimate: DistanceEstimate? = nil
    @Published var realDistanceEstimateKey: String = ""

    var distanceQueryKey: String {
        guard let h = selectedHospital else { return "" }
        let cleanAddr = pickupAddress.trimmingCharacters(in: .whitespacesAndNewlines)
        return "\(cleanAddr)|\(String(format: "%.4f", pickupLat)),\(String(format: "%.4f", pickupLng))|\(h.id)"
    }

    var distanceEstimate: DistanceEstimate? {
        guard let h = selectedHospital else { return nil }
        if let real = realDistanceEstimate, realDistanceEstimateKey == distanceQueryKey {
            return real
        }
        return HospitalDistanceEngine.estimateRoundTrip(
            fromLat: pickupLat,
            fromLng: pickupLng,
            toHospital: h
        )
    }

    @MainActor
    func refreshRealDrivingDistance() async {
        guard let h = selectedHospital else {
            realDistanceEstimate = nil
            realDistanceEstimateKey = ""
            return
        }
        let queryKey = distanceQueryKey
        let cleanAddr = pickupAddress.trimmingCharacters(in: .whitespacesAndNewlines)
        let est = await HospitalDistanceEngine.fetchRealDrivingEstimate(
            pickupAddress: cleanAddr,
            pickupLat: pickupLat,
            pickupLng: pickupLng,
            toHospital: h,
            isExactAddress: !cleanAddr.isEmpty
        )
        guard !Task.isCancelled, self.distanceQueryKey == queryKey else { return }
        self.realDistanceEstimate = est
        self.realDistanceEstimateKey = queryKey
    }

    func validSelectedCoupon(from coupons: [CouponItem]) -> CouponItem? {
        guard let selId = selectedCouponId, !selId.isEmpty else { return nil }
        guard let coupon = coupons.first(where: { $0.id == selId && !$0.isUsed }) else { return nil }
        let preGross = BookingPricingEngine.calculate(
            trim: selectedTrim,
            petCount: effectivePetCount,
            waitingPackageHours: waitingHours,
            petWeightKg: petWeightKg,
            distanceSurcharge: distanceEstimate?.surchargeWon ?? 0,
            couponDiscount: 0,
            requestedPoints: 0,
            availablePoints: 0
        ).grossTotal
        return preGross >= coupon.minOrderAmount ? coupon : nil
    }

    func breakdown(availablePoints: Int, coupons: [CouponItem] = []) -> PriceBreakdown {
        let validCoupon = validSelectedCoupon(from: coupons)
        return BookingPricingEngine.calculate(
            trim: selectedTrim,
            petCount: effectivePetCount,
            waitingPackageHours: waitingHours,
            petWeightKg: petWeightKg,
            distanceSurcharge: distanceEstimate?.surchargeWon ?? 0,
            couponDiscount: validCoupon?.discountAmount ?? 0,
            requestedPoints: usePointsAmount,
            availablePoints: availablePoints
        )
    }

    func maxUsablePoints(availablePoints: Int, coupons: [CouponItem] = []) -> Int {
        let bd = breakdown(availablePoints: availablePoints, coupons: coupons)
        return min(availablePoints, max(0, bd.grossTotal - bd.couponDiscount))
    }

    var hasSignature: Bool {
        signatureStrokes.contains { $0.count >= 2 }
    }

    var hasDoorlockSignature: Bool {
        !doorlockSignatureDataUrl.isEmpty || doorlockSignatureStrokes.contains { $0.count >= 2 }
    }

    var combinedDoorlockText: String {
        let lobby = lobbyPassword.trimmingCharacters(in: .whitespacesAndNewlines)
        let door = doorlockPassword.trimmingCharacters(in: .whitespacesAndNewlines)
        var parts: [String] = []
        if !lobby.isEmpty { parts.append("공동현관: \(lobby)") }
        if !door.isEmpty { parts.append("도어락: \(door)") }
        return parts.joined(separator: " / ")
    }

    var trimAccentColor: Color {
        switch selectedTrim {
        case .reserved: return BaldongTheme.accentTealDark
        case .walkIn: return Color(hex: 0xB45309)
        case .emergency: return BaldongTheme.accentRed
        }
    }

    var resolvedPurposeSummary: String {
        var list: [String] = []
        if isCareSelected { list.append("병원 진찰") }
        if isMedicineSelected { list.append("처방약 수령") }
        if isSurgerySelected { list.append("수술/마취 검사") }
        return list.isEmpty ? "일반 진료" : list.joined(separator: ", ")
    }

    var resolvedEntrySummary: String {
        if homeEntryType.contains("도어락") && !combinedDoorlockText.isEmpty {
            return "출입: 도어락 비밀번호 암호화 (보안유의사항 전자서명 완료)"
        } else if homeEntryType.contains("블루투스") || homeEntryType.contains("스마트키") {
            return "출입: 블루투스 스마트키 (\(homeEntryNote))"
        } else if homeEntryType.contains("경비실") || homeEntryType.contains("보관함") {
            return "출입: 경비실/보관함 (\(homeEntryNote))"
        }
        return "출입: 보호자 직접 배웅"
    }

    var paymentDescriptionText: String {
        switch selectedPaymentMethod {
        case "네이버페이": return "• 네이버페이 포인트/머니 및 등록 카드로 1초 간편 결제됩니다."
        case "카카오페이": return "• 카카오톡 및 카카오페이 머니/카드로 안전 결제됩니다."
        case "토스페이": return "• 토스 앱 인증을 통해 쉽고 안전하게 결제됩니다."
        default: return "• 앱에 등록된 신용/체크카드로 안심 정산됩니다."
        }
    }

    func geocodePickupAddress(_ raw: String) {
        let cleaned = raw
            .replacingOccurrences(of: #"\[[^\]]+\]"#, with: "", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        guard cleaned.count >= 4 else { return }
        geocoder.cancelGeocode()
        geocoder.geocodeAddressString(cleaned, in: nil, preferredLocale: Locale(identifier: "ko_KR")) { [weak self] placemarks, _ in
            if let coord = placemarks?.first?.location?.coordinate, coord.latitude > 30.0 {
                DispatchQueue.main.async {
                    self?.pickupLat = coord.latitude
                    self?.pickupLng = coord.longitude
                }
            }
        }
    }

    func prefill(from store: BaldongAppStore) {
        guard !didPrefill else { return }
        didPrefill = true
        selectedTrim = store.selectedTrimForBooking
        let active = store.activePet
        selectedPetIds = active.id.isEmpty ? [] : [active.id]
        species = active.species.isEmpty ? "강아지" : active.species
        petName = active.name
        petWeightText = active.weight.isEmpty ? "4.5" : active.weight
        ownerName = store.profile.ownerName
        ownerPhone = store.profile.ownerPhone
        pickupAddress = store.profile.pickupAddress
        detailAddress = store.profile.detailAddress
        // 보안 원칙: 도어락·공동현관 비밀번호는 이전 예약에서 절대 자동 입력하지 않음
        doorlockPassword = ""
        lobbyPassword = ""
        pickupLat = store.currentUserLat
        pickupLng = store.currentUserLng

        if let h = store.selectedHospitalForBooking {
            selectedHospital = h
        } else if !store.lastBookedHospitalName.isEmpty,
                  let lastH = store.findHospital(named: store.lastBookedHospitalName) {
            selectedHospital = lastH
        } else if !active.hospital.isEmpty {
            selectedHospital = store.findHospital(named: active.hospital)
        } else if let favH = store.favoriteHospitals.first,
                  let foundFav = store.findHospital(named: favH) {
            selectedHospital = foundFav
        }

        if let pre = store.quickBookingPrefill {
            selectedTrim = pre.trim
            if pre.waitingPackageHours > 0 { waitingHours = pre.waitingPackageHours }
            if !pre.hospitalName.isEmpty {
                selectedHospital = store.findHospital(named: pre.hospitalName) ?? selectedHospital
            }
            if !pre.pickupAddress.isEmpty { pickupAddress = pre.pickupAddress }
            if !pre.pickupDetailAddress.isEmpty { detailAddress = pre.pickupDetailAddress }
            if !pre.symptomNote.isEmpty { customSymptomNote = pre.symptomNote }
        }

        if !pickupAddress.isEmpty {
            geocodePickupAddress(pickupAddress)
        }
        isPetAddressExpanded =
            pickupAddress.trimmingCharacters(in: .whitespaces).isEmpty ||
            petName.trimmingCharacters(in: .whitespaces).isEmpty ||
            ownerName.trimmingCharacters(in: .whitespaces).isEmpty ||
            ownerPhone.trimmingCharacters(in: .whitespaces).isEmpty
        ensurePickupBeforeHospitalTime()
    }

    /// 🏥 병원 예약 진료 시 가드 픽업 시각이 항상 병원 예약 시각보다 이전이 되도록 자동 보정
    func ensurePickupBeforeHospitalTime(notifyStore: BaldongAppStore? = nil) {
        guard selectedTrim == .reserved else { return }
        let slots = BookingFormModel.timeSlots
        var hospIdx = slots.firstIndex(of: selectedHospitalSlot) ?? -1
        if hospIdx == 0, slots.count > 1 {
            selectedHospitalSlot = slots[1]
            hospIdx = 1
        }
        let pickupIdx = slots.firstIndex(of: selectedPickupSlot) ?? -1
        if hospIdx > 0 && (pickupIdx < 0 || pickupIdx >= hospIdx) {
            let adjustedSlot = slots[max(0, hospIdx - 2)]
            selectedPickupSlot = adjustedSlot
            notifyStore?.showToast("🚙 가드 픽업 시각이 병원 예약 전(\(adjustedSlot))으로 자동 조정되었습니다.")
        }
    }

    func resolvedPrimaryHospitalName(from store: BaldongAppStore) -> String {
        let chosenPets = store.pets.filter { selectedPetIds.contains($0.id) }
        if let first = chosenPets.first, !first.hospital.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            return first.hospital.trimmingCharacters(in: .whitespacesAndNewlines)
        }
        return store.activePet.hospital.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    func syncSelectedPetsInfo(from store: BaldongAppStore) {
        let chosenPets = store.pets.filter { selectedPetIds.contains($0.id) }
        if let first = chosenPets.first {
            species = first.species
            petName = chosenPets.map { $0.name }.joined(separator: ", ")
            let maxW = chosenPets.map { $0.weightDouble }.max() ?? 4.5
            petWeightText = String(format: "%.1f", maxW)
            let primaryHosp = first.hospital.trimmingCharacters(in: .whitespacesAndNewlines)
            if !primaryHosp.isEmpty, let found = store.findHospital(named: primaryHosp) {
                selectedHospital = found
            }
        }
    }

    /// "오전 09:30" / "오후 01:00" 슬롯 문자열을 하루 기준 분(minute) 정수로 변환
    func minutesFromSlot(_ slot: String) -> Int? {
        let trimmed = slot.trimmingCharacters(in: .whitespacesAndNewlines)
        let isPM = trimmed.contains("오후")
        let isAM = trimmed.contains("오전")
        let timePart = trimmed
            .replacingOccurrences(of: "오전", with: "")
            .replacingOccurrences(of: "오후", with: "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        let comps = timePart.split(separator: ":")
        guard comps.count == 2, let rawHour = Int(comps[0]), let minute = Int(comps[1]) else { return nil }
        var hour = rawHour
        if isPM && hour < 12 { hour += 12 }
        if isAM && hour == 12 { hour = 0 }
        return hour * 60 + minute
    }

    /// 일정 유효성 실시간 메시지 (Step 1 인라인 안내 배너용)
    var scheduleValidationWarning: String? {
        if selectedDateIndex == 0, let pickupMins = minutesFromSlot(selectedPickupSlot) {
            let cal = Calendar.current
            let now = Date()
            let nowMins = cal.component(.hour, from: now) * 60 + cal.component(.minute, from: now)
            if pickupMins < nowMins {
                return "오늘 이미 지난 픽업 시각(\(selectedPickupSlot))입니다. 이후 시간대 또는 내일 이후를 선택해 주세요."
            }
        }
        if selectedTrim == .reserved,
           let pickupMins = minutesFromSlot(selectedPickupSlot),
           let hospMins = minutesFromSlot(selectedHospitalSlot),
           pickupMins >= hospMins {
            return "가드 픽업 시각(\(selectedPickupSlot))은 병원 예약 시각(\(selectedHospitalSlot))보다 이전이어야 합니다."
        }
        return nil
    }

    func validateStep1() -> Bool {
        if pickupAddress.trimmingCharacters(in: .whitespaces).isEmpty {
            isPetAddressExpanded = true
            errorAlert = "📍 픽업 자택 도로명 주소를 먼저 검색해 주세요!"
            return false
        }
        if selectedHospital == nil {
            errorAlert = "🏥 방문하실 동물병원을 부산·양산 동물병원 리스트에서 선택해 주세요."
            return false
        }
        if selectedDateIndex == 0, let pickupMins = minutesFromSlot(selectedPickupSlot) {
            let cal = Calendar.current
            let now = Date()
            let nowMins = cal.component(.hour, from: now) * 60 + cal.component(.minute, from: now)
            if pickupMins < nowMins {
                errorAlert = "🕒 오늘 이미 지난 픽업 시각(\(selectedPickupSlot))은 선택할 수 없습니다. 현재 시각 이후 또는 내일 이후 날짜로 선택해 주세요."
                return false
            }
        }
        if selectedTrim == .reserved,
           let pickupMins = minutesFromSlot(selectedPickupSlot),
           let hospMins = minutesFromSlot(selectedHospitalSlot),
           pickupMins >= hospMins {
            errorAlert = "🕒 가드 픽업 시각(\(selectedPickupSlot))은 병원 진료 예약 시각(\(selectedHospitalSlot))보다 이전이어야 합니다."
            return false
        }
        if petName.trimmingCharacters(in: .whitespaces).isEmpty {
            isPetAddressExpanded = true
            errorAlert = "🐾 반려동물 이름을 입력해 주세요."
            return false
        }
        let cleanedWeight = petWeightText.replacingOccurrences(of: "kg", with: "").trimmingCharacters(in: .whitespacesAndNewlines)
        if !cleanedWeight.isEmpty, let w = Double(cleanedWeight), w <= 0 || w > 120 {
            isPetAddressExpanded = true
            errorAlert = "⚖️ 반려동물 체중은 0보다 큰 올바른 숫자(kg)로 입력해 주세요."
            return false
        }
        if ownerName.trimmingCharacters(in: .whitespaces).isEmpty {
            isPetAddressExpanded = true
            errorAlert = "👤 보호자 실명을 입력해 주세요."
            return false
        }
        let phoneDigits = ownerPhone.filter { $0.isNumber }
        if phoneDigits.count < 9 || phoneDigits.count > 11 {
            isPetAddressExpanded = true
            errorAlert = "📞 보호자 휴대폰 번호를 정확히 입력해 주세요. (예: 010-1234-5678)"
            return false
        }
        return true
    }

    func validateStep2() -> Bool {
        if homeEntryType.contains("도어락") {
            if !doorlockLiabilityAgreed || !hasDoorlockSignature {
                errorAlert = "🔐 도어락 출입 보안 유의사항 동의 및 전자 서명을 완료해 주세요."
                showDoorlockAgreementSheet = true
                return false
            }
            if doorlockPassword.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                errorAlert = "🔑 자택 도어락 비밀번호를 입력해 주세요."
                return false
            }
        }
        return true
    }

    func goToStep2() {
        guard validateStep1() else { return }
        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
        withAnimation { bookingStep = 2 }
    }

    func goToStep3() {
        guard validateStep1() else { return }
        guard validateStep2() else { return }
        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
        withAnimation { bookingStep = 3 }
    }

    func navigateToStep(_ target: Int) {
        guard target != bookingStep else { return }
        if target < bookingStep {
            UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
            withAnimation { bookingStep = target }
        } else if target == 2 {
            goToStep2()
        } else if target == 3 {
            goToStep3()
        }
    }

    /// 하단 스티키 바 실시간 요금 산정 요약 힌트
    func livePriceHintText(availablePoints: Int, coupons: [CouponItem]) -> String {
        let bd = breakdown(availablePoints: availablePoints, coupons: coupons)
        var parts: [String] = ["기본 \(BaldongTheme.formatWon(bd.basePrice))"]
        if bd.multiPetAddOn > 0 { parts.append("다둥이 +\(BaldongTheme.formatWon(bd.multiPetAddOn))") }
        if bd.weightSurcharge > 0 { parts.append("체중 +\(BaldongTheme.formatWon(bd.weightSurcharge))") }
        if bd.distanceSurcharge > 0 {
            parts.append("거리 +\(BaldongTheme.formatWon(bd.distanceSurcharge))")
        } else if let est = distanceEstimate {
            parts.append("왕복 \(String(format: "%.1f", est.roundTripKm))km 무료")
        }
        if bd.waitingPackagePrice > 0 { parts.append("대기 +\(BaldongTheme.formatWon(bd.waitingPackagePrice))") }
        let discount = bd.couponDiscount + bd.appliedPoints
        if discount > 0 { parts.append("할인 -\(BaldongTheme.formatWon(discount))") }
        return parts.joined(separator: " · ")
    }

    func openPaymentGateway(store: BaldongAppStore, onDismiss: @escaping () -> Void) {
        guard !isFinalizingOrder else { return }
        guard selectedHospital != nil else { return }
        guard proxyConsentAgreed else {
            errorAlert = "📋 동물병원 대리 수속·진료 동행 위임에 체크 동의해 주세요!"
            return
        }
        guard hasSignature else {
            errorAlert = "✍️ 병원 데스크 제시용 보호자 자필 전자서명을 입력해 주세요!"
            return
        }
        let bd = breakdown(availablePoints: store.profile.points, coupons: store.coupons)
        // 포인트 전액 결제(최종 결제금액 0원) 시 PG SDK(0원 오류) 생략 후 즉시 예약 확정
        if bd.finalPayableAmount <= 0 {
            let pointOrderId = "BALDONG_PT_\(Int64(Date().timeIntervalSince1970 * 1000))"
            let res = BaldongPaymentResult(
                orderId: pointOrderId,
                paymentKey: "point_full_\(Int64(Date().timeIntervalSince1970 * 1000))",
                amount: 0,
                method: "포인트 전액결제",
                isSandbox: false,
                provider: .tossPay,
                providerDisplayName: "포인트 전액결제",
                detailLabel: "\(BaldongTheme.formatNumber(bd.appliedPoints))P 사용"
            )
            finalizeOrderWithPayment(res, store: store, onDismiss: onDismiss)
            return
        }
        showPaymentGatewaySheet = true
    }

    func finalizeOrderWithPayment(_ pgResult: BaldongPaymentResult, store: BaldongAppStore, onDismiss: @escaping () -> Void) {
        guard !isFinalizingOrder else { return }
        guard let hospital = selectedHospital else { return }
        isFinalizingOrder = true

        let activeCoupon = validSelectedCoupon(from: store.coupons)
        let bd = breakdown(availablePoints: store.profile.points, coupons: store.coupons)
        let orderId = BookingItem.generateOrderId()
        let fullAddr = "\(pickupAddress) \(detailAddress)".trimmingCharacters(in: .whitespacesAndNewlines)
        let symptomStr = selectedSymptoms.isEmpty ? "상세상담" : selectedSymptoms.sorted().joined(separator: ", ")
        let insuranceNote = hasPetInsurance ? " | 🐾 펫보험: \(selectedInsuranceCompany) (진단서/영수증 첨부 필수)" : ""
        let distNote: String = {
            guard let est = distanceEstimate else { return "" }
            let kmStr = String(format: "%.1f", est.roundTripKm)
            return est.surchargeWon > 0
                ? " | 📏 예상거리(왕복 \(kmStr)km): +\(BaldongTheme.formatWon(est.surchargeWon))"
                : " | 📏 예상거리(왕복 \(kmStr)km 무료)"
        }()
        let couponNote = (activeCoupon != nil && bd.couponDiscount > 0)
            ? " | 🎟️ 쿠폰(\(activeCoupon!.title)) -\(BaldongTheme.formatWon(bd.couponDiscount))"
            : ""
        let pointNote = bd.appliedPoints > 0
            ? " | 💰 포인트 \(BaldongTheme.formatNumber(bd.appliedPoints))P 차감 적용"
            : ""
        let modeTag = pgResult.isSandbox ? "선예약접수" : "실결제승인"
        let detailSuffix = pgResult.detailLabel.isEmpty ? "" : " (\(pgResult.detailLabel))"
        let pgNote = " | 💳 [PG결제:\(pgResult.providerDisplayName)\(detailSuffix) · \(modeTag) | 주문번호:\(pgResult.orderId) | 결제키:\(pgResult.paymentKey)]"
        let hospitalSlotNote = selectedTrim == .reserved ? " | 🏥 병원 예약시각: \(selectedHospitalSlot)" : ""
        let combinedNote = "📍 주소: \(fullAddr)\(hospitalSlotNote) | 목적: \(resolvedPurposeSummary) | 과목: \(selectedDepartment) (\(symptomStr)) | \(resolvedEntrySummary)"
            + (customSymptomNote.isEmpty ? "" : " | 메모: \(customSymptomNote)")
            + insuranceNote
            + distNote
            + " | 📋 대리위임서명완료(\(vetFeeApprovalLimit))"
            + couponNote
            + pointNote
            + pgNote

        let displayMethod = bd.finalPayableAmount <= 0 ? "포인트 전액결제" : selectedPaymentMethod
        let priceLabel = pgResult.isSandbox
            ? "[\(displayMethod) · 배차후결제] \(BaldongTheme.formatWon(bd.finalPayableAmount))"
            : "[\(displayMethod)] \(BaldongTheme.formatWon(bd.finalPayableAmount))"

        let cleanPetName = String(petName.trimmingCharacters(in: .whitespaces).prefix(58))
        let cleanOwnerName = String(ownerName.trimmingCharacters(in: .whitespaces).prefix(58))
        let cleanOwnerPhone = String(ownerPhone.trimmingCharacters(in: .whitespaces).prefix(28))
        let cleanPickupAddr = String(fullAddr.prefix(235))
        let cleanHospitalName = String(hospital.name.prefix(118))

        let newOrder = BookingItem(
            id: orderId,
            userId: store.profile.userId,
            userEmail: store.profile.userEmail,
            serviceTrim: selectedTrim.rawValue,
            serviceType: selectedTrim == .emergency ? "🚨 긴급 응급 출동" : (selectedTrim == .walkIn ? "🚗 당일 미예약 이동" : "📅 병원 예약 진료 동행"),
            species: species,
            petName: cleanPetName,
            ownerName: cleanOwnerName,
            ownerPhone: cleanOwnerPhone,
            pickupAddress: cleanPickupAddr,
            hospitalName: cleanHospitalName,
            time: formattedBookingDateTime,
            status: "접수 대기 (배차 대기)",
            dispatchStatus: "배차 대기",
            assignedGuardName: "",
            vehicleInfo: "발동 케어카 (펫전용차)",
            symptomNote: String(combinedNote.prefix(980)),
            estimatedPrice: priceLabel,
            waitingPackageHours: waitingHours,
            isCompleted: false,
            usedPoints: bd.appliedPoints,
            couponId: activeCoupon?.id ?? "",
            multiPetDiscountAmount: bd.multiPetAddOn,
            selectedPetList: petName,
            familyPhone: familyPhone.trimmingCharacters(in: .whitespaces),
            petTags: selectedPetTags.sorted().joined(separator: ", "),
            vetQuestions: vetQuestion.trimmingCharacters(in: .whitespaces),
            trackingToken: "TRK_\(orderId.filter { $0.isLetter || $0.isNumber })_BALDONG",
            estimatedRoundTripKm: distanceEstimate?.roundTripKm ?? 0.0,
            distanceSurcharge: bd.distanceSurcharge,
            proxyConsentAgreed: proxyConsentAgreed,
            vetFeeApprovalLimit: vetFeeApprovalLimit,
            proxySignatureDataUrl: Self.renderProxySignatureDataUrl(signatureStrokes),
            proxySignedAt: hasSignature ? Int64(Date().timeIntervalSince1970 * 1000) : 0,
            doorlockLiabilityAgreed: homeEntryType.contains("도어락") && doorlockLiabilityAgreed,
            doorlockSignatureDataUrl: homeEntryType.contains("도어락") ? doorlockSignatureDataUrl : "",
            doorlockSignedAt: homeEntryType.contains("도어락") ? doorlockSignedAt : 0,
            encryptedDoorlock: (homeEntryType.contains("도어락") && !combinedDoorlockText.isEmpty)
                ? DoorlockSecurityHelper.encrypt(combinedDoorlockText)
                : "",
            doorlockPurged: false
        )

        store.profile.ownerName = cleanOwnerName
        store.profile.ownerPhone = cleanOwnerPhone
        store.profile.pickupAddress = pickupAddress.trimmingCharacters(in: .whitespaces)
        store.profile.detailAddress = detailAddress.trimmingCharacters(in: .whitespaces)
        // 로컬만 먼저 반영하고, submitOrder 내부에서 차감 후 포인트와 함께 클라우드 1회 원자 저장 (레이스 컨디션 방지)
        store.saveProfile(syncCloud: false)
        store.quickBookingPrefill = nil
        store.selectedHospitalForBooking = nil

        let pgToastLabel = pgResult.isSandbox
            ? "\(pgResult.providerDisplayName) 선예약 접수"
            : "\(pgResult.providerDisplayName) 결제 승인"
        store.submitOrder(newOrder, usedPoints: bd.appliedPoints) { synced in
            if synced && bd.finalPayableAmount > 0 && !pgResult.paymentKey.isEmpty {
                FirebaseSyncService.shared.callCloudFunction(
                    name: "confirmPgPayment",
                    data: [
                        "orderId": newOrder.id,
                        "paymentKey": pgResult.paymentKey,
                        "amount": pgResult.amount,
                        "provider": pgResult.provider.rawValue,
                        "isExtraFee": false
                    ]
                ) { _, _ in }
            }
            store.selectedTab = .orders
            store.showToast(
                synced
                    ? "✅ [\(pgToastLabel)] '\(newOrder.petName)' 예약 접수 완료! 실시간 지도·예약 내역에 연동되었습니다."
                    : "✅ [\(pgToastLabel)] '\(newOrder.petName)' 예약 접수 완료! 가드 승낙 전까지 무료 취소 가능합니다."
            )
            onDismiss()
        }
    }

    /// ✍️ 병원 데스크 대리진료 위임 자필 서명 스트로크를 PNG Data URL로 렌더링 (Android · Web Admin 1:1)
    static func renderProxySignatureDataUrl(_ strokes: [[CGPoint]]) -> String {
        let validStrokes = strokes.filter { $0.count >= 2 }
        guard !validStrokes.isEmpty else { return "" }
        var minX = CGFloat.greatestFiniteMagnitude
        var minY = CGFloat.greatestFiniteMagnitude
        var maxX = -CGFloat.greatestFiniteMagnitude
        var maxY = -CGFloat.greatestFiniteMagnitude
        for stroke in validStrokes {
            for pt in stroke {
                minX = min(minX, pt.x)
                minY = min(minY, pt.y)
                maxX = max(maxX, pt.x)
                maxY = max(maxY, pt.y)
            }
        }
        let targetSize = CGSize(width: 420, height: 160)
        let pad: CGFloat = 16
        let srcW = max(maxX - minX, 40)
        let srcH = max(maxY - minY, 40)
        let scale = min((targetSize.width - pad * 2) / srcW, (targetSize.height - pad * 2) / srcH)
        let offsetX = (targetSize.width - srcW * scale) * 0.5 - minX * scale
        let offsetY = (targetSize.height - srcH * scale) * 0.5 - minY * scale

        let renderer = UIGraphicsImageRenderer(size: targetSize)
        let image = renderer.image { ctx in
            UIColor.white.setFill()
            ctx.fill(CGRect(origin: .zero, size: targetSize))
            let cg = ctx.cgContext
            cg.setStrokeColor(UIColor(red: 0.06, green: 0.09, blue: 0.16, alpha: 1.0).cgColor)
            cg.setLineWidth(4.0)
            cg.setLineCap(.round)
            cg.setLineJoin(.round)
            for stroke in validStrokes {
                cg.beginPath()
                cg.move(to: CGPoint(x: stroke[0].x * scale + offsetX, y: stroke[0].y * scale + offsetY))
                for pt in stroke.dropFirst() {
                    cg.addLine(to: CGPoint(x: pt.x * scale + offsetX, y: pt.y * scale + offsetY))
                }
                cg.strokePath()
            }
        }
        guard let pngData = image.pngData() else { return "" }
        return "data:image/png;base64,\(pngData.base64EncodedString())"
    }
}

/// Android HomeScreenContent.kt의 2단계 예약/가결제 UI(섹션 0~9 + Step 2) + 한국어 Leaflet 경로 지도 1:1 완전 일치 구현
struct BookingView: View {
    @EnvironmentObject private var store: BaldongAppStore
    @Environment(\.dismiss) private var dismiss
    @StateObject private var form = BookingFormModel()

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                // 상단 헤더 (Android AlertDialog Title 영역 1:1 동일)
                BookingHeaderBannerView(form: form, onDismiss: { dismiss() })

                ScrollViewReader { scrollProxy in
                    ScrollView {
                        VStack(alignment: .leading, spacing: 12) {
                            Color.clear.frame(height: 0).id("bookingTopAnchor")

                            if let banner = store.quickBookingPrefill?.bannerMessage, !banner.isEmpty {
                                Text(banner)
                                    .font(.system(size: 11.5, weight: .bold))
                                    .foregroundColor(BaldongTheme.accentGreenDark)
                                    .padding(10)
                                    .frame(maxWidth: .infinity, alignment: .leading)
                                    .background(BaldongTheme.softGreenBg)
                                    .cornerRadius(10)
                                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softGreenBorder, lineWidth: 1))
                            }

                            if form.bookingStep == 1 {
                                BookingStep1View(form: form)
                            } else if form.bookingStep == 2 {
                                BookingStep2OptionsView(form: form)
                            } else {
                                BookingStep3PaymentView(form: form)
                            }
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 12)
                    }
                    .scrollDismissesKeyboard(.interactively)
                    .baldongKeyboardDoneToolbar()
                    .background(BaldongTheme.background)
                    .onChange(of: form.bookingStep) { _ in
                        withAnimation(.easeOut(duration: 0.2)) {
                            scrollProxy.scrollTo("bookingTopAnchor", anchor: .top)
                        }
                    }
                }

                // 하단 고정 실시간 요금 & 액션 버튼 바 (3단계 공통 스티키 바)
                BookingBottomActionBarView(
                    form: form,
                    onDismiss: { dismiss() },
                    onGoToStep2: { form.goToStep2() },
                    onGoToStep3: { form.goToStep3() },
                    onOpenPayment: {
                        form.openPaymentGateway(store: store) { dismiss() }
                    }
                )
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .toolbar(.hidden, for: .navigationBar)
            .task(id: form.distanceQueryKey) {
                await form.refreshRealDrivingDistance()
            }
            .sheet(isPresented: $form.showHospitalPicker) {
                HospitalPickerSheet(
                    hospitals: store.hospitals,
                    selectedHospitalName: form.selectedHospital?.name ?? "",
                    primaryHospitalName: form.resolvedPrimaryHospitalName(from: store)
                ) { picked in
                    form.selectedHospital = picked
                }
            }
            .sheet(isPresented: $form.showAddressSearch) {
                KakaoAddressSearchSheet { zip, road in
                    let cleanZip = zip.trimmingCharacters(in: .whitespacesAndNewlines)
                    let cleanRoad = road.trimmingCharacters(in: .whitespacesAndNewlines)
                    let formatted = cleanZip.isEmpty ? cleanRoad : "[\(cleanZip)] \(cleanRoad)"
                    form.pickupAddress = formatted
                    form.geocodePickupAddress(cleanRoad)
                    // 우편번호/주소 선택 즉시 보호자 프로필 및 서버 DB(관리자 홈페이지 포함)에 자동 저장
                    store.profile.pickupAddress = formatted
                    let cleanDetail = form.detailAddress.trimmingCharacters(in: .whitespacesAndNewlines)
                    if !cleanDetail.isEmpty {
                        store.profile.detailAddress = cleanDetail
                    }
                    store.saveProfile(syncCloud: true, syncAddressFields: true)
                    store.showToast("📮 우편번호·픽업 주소가 자동 저장되었습니다!")
                }
            }
            .onDisappear {
                let cleanAddr = form.pickupAddress.trimmingCharacters(in: .whitespacesAndNewlines)
                let cleanDetail = form.detailAddress.trimmingCharacters(in: .whitespacesAndNewlines)
                let cleanOwner = form.ownerName.trimmingCharacters(in: .whitespacesAndNewlines)
                let cleanPhone = form.ownerPhone.trimmingCharacters(in: .whitespacesAndNewlines)
                var changed = false
                if !cleanAddr.isEmpty && cleanAddr != store.profile.pickupAddress {
                    store.profile.pickupAddress = cleanAddr
                    changed = true
                }
                if !cleanDetail.isEmpty && cleanDetail != store.profile.detailAddress {
                    store.profile.detailAddress = cleanDetail
                    changed = true
                }
                if !cleanOwner.isEmpty && cleanOwner != store.profile.ownerName {
                    store.profile.ownerName = cleanOwner
                    changed = true
                }
                if !cleanPhone.isEmpty && cleanPhone != store.profile.ownerPhone {
                    store.profile.ownerPhone = cleanPhone
                    changed = true
                }
                if changed {
                    store.saveProfile(syncCloud: true, syncAddressFields: true)
                }
            }
            .sheet(isPresented: $form.showPickupTimeSheet) {
                BookingTimeSlotPickerSheet(
                    title: "🚗 가드 자택 픽업 시각 선택",
                    subtitle: form.selectedTrim == .reserved
                        ? "🏥 병원 예약 시각(\(form.selectedHospitalSlot)) 이전 시간대만 선택할 수 있습니다."
                        : "운영시간 09:00 ~ 18:30 (30분 단위)",
                    availableSlots: BookingFormModel.timeSlots,
                    maxExclusiveSlot: form.selectedTrim == .reserved ? form.selectedHospitalSlot : nil,
                    selected: $form.selectedPickupSlot,
                    isPresented: $form.showPickupTimeSheet
                )
            }
            .sheet(isPresented: $form.showHospitalTimeSheet) {
                BookingTimeSlotPickerSheet(
                    title: "🏥 병원 진료 예약 시각 선택",
                    subtitle: "병원에 미리 예약하신 진료 시각을 선택해 주세요. (09:30 ~ 18:30)",
                    availableSlots: Array(BookingFormModel.timeSlots.dropFirst()),
                    maxExclusiveSlot: nil,
                    selected: $form.selectedHospitalSlot,
                    isPresented: $form.showHospitalTimeSheet,
                    onSelect: { _ in
                        form.ensurePickupBeforeHospitalTime(notifyStore: store)
                    }
                )
            }
            .sheet(isPresented: $form.showExpandedRouteMap) {
                if let h = form.selectedHospital {
                    NavigationStack {
                        BaldongLeafletMapView(
                            bookedHospitalName: h.name,
                            homeLat: form.pickupLat,
                            homeLng: form.pickupLng,
                            homeAddress: form.pickupAddress.isEmpty ? "자택 픽업지" : form.pickupAddress,
                            centerLat: (form.pickupLat + h.lat) / 2.0,
                            centerLng: (form.pickupLng + h.lng) / 2.0,
                            zoomLevel: 12,
                            filterMode: .hospitalOnly,
                            showFilterBar: true
                        )
                        .ignoresSafeArea(edges: .bottom)
                        .navigationTitle("🗺️ 픽업지 ➔ \(h.name)")
                        .navigationBarTitleDisplayMode(.inline)
                        .toolbar {
                            ToolbarItem(placement: .navigationBarTrailing) {
                                Button("닫기") { form.showExpandedRouteMap = false }
                            }
                        }
                    }
                }
            }
            .sheet(isPresented: $form.showDoorlockAgreementSheet) {
                DoorlockSecurityAgreementSheet(form: form)
            }
            .sheet(isPresented: $form.showPaymentGatewaySheet) {
                let bd = form.breakdown(availablePoints: store.profile.points, coupons: store.coupons)
                PaymentGatewaySheet(
                    orderName: "\(form.selectedTrim.rawValue) (\(form.petName.isEmpty ? "반려동물" : form.petName) · \(form.selectedHospital?.name ?? "동물병원"))",
                    amount: bd.finalPayableAmount,
                    customerName: form.ownerName,
                    selectedMethod: form.selectedPaymentMethod,
                    onPaymentSuccess: { pgResult in
                        form.finalizeOrderWithPayment(pgResult, store: store) { dismiss() }
                    },
                    onPaymentFail: { errMsg in
                        form.errorAlert = "결제가 취소/실패되었습니다: \(errMsg)"
                    }
                )
            }
            .alert("확인 필요", isPresented: Binding(get: { form.errorAlert != nil }, set: { if !$0 { form.errorAlert = nil } })) {
                Button("확인", role: .cancel) {}
            } message: {
                Text(form.errorAlert ?? "")
            }
            .onAppear {
                form.prefill(from: store)
            }
            .onDisappear {
                store.quickBookingPrefill = nil
                store.selectedHospitalForBooking = nil
            }
        }
    }
}

// MARK: - 상단 3단계 진행 헤더 (Android 3-Step Simplified Booking Header 1:1)
private struct BookingHeaderBannerView: View {
    @ObservedObject var form: BookingFormModel
    let onDismiss: () -> Void

    private var headerTitle: String {
        switch form.bookingStep {
        case 1: return "기본 예약"
        case 2: return "출입 방식 & 케어 옵션"
        default: return "최종 확인 · 서명 · 결제"
        }
    }

    private var headerSubtitle: String {
        switch form.bookingStep {
        case 1: return "서비스·병원·일정만 선택하면 요금이 자동 계산됩니다"
        case 2: return "자택 출입 방식과 대기시간·세부 옵션을 선택해 주세요"
        default: return "예약 내역과 대리 위임 서명 후 안전하게 결제를 확정하세요"
        }
    }

    private let stepLabels: [(Int, String)] = [
        (1, "1. 기본 예약"),
        (2, "2. 출입·옵션"),
        (3, "3. 서명·결제")
    ]

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .center, spacing: 8) {
                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 7) {
                        Text(headerTitle)
                            .font(.system(size: 16.5, weight: .heavy))
                            .foregroundColor(form.selectedTrim == .emergency && form.bookingStep == 1 ? BaldongTheme.accentRed : BaldongTheme.textPrimary)
                            .lineLimit(1)
                        Text("\(form.bookingStep) / 3 단계")
                            .font(.system(size: 10.5, weight: .heavy))
                            .foregroundColor(.white)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 3)
                            .background(form.bookingStep == 3 ? BaldongTheme.accentTealDark : BaldongTheme.accentSky)
                            .clipShape(Capsule())
                    }
                    Text(headerSubtitle)
                        .font(.system(size: 11, weight: .medium))
                        .foregroundColor(BaldongTheme.textSecondary)
                        .lineLimit(1)
                }
                Spacer(minLength: 4)
                Button(action: onDismiss) {
                    Image(systemName: "xmark")
                        .font(.system(size: 14, weight: .bold))
                        .foregroundColor(BaldongTheme.textSecondary)
                        .frame(width: 30, height: 30)
                        .background(BaldongTheme.softSlateBg)
                        .clipShape(Circle())
                }
                .buttonStyle(.plain)
            }

            // 3단계 클릭 가능한 프로그레스 바
            HStack(spacing: 6) {
                ForEach(stepLabels, id: \.0) { stepIdx, label in
                    let isActive = form.bookingStep == stepIdx
                    let isDone = form.bookingStep > stepIdx
                    Button(action: { form.navigateToStep(stepIdx) }) {
                        VStack(spacing: 4) {
                            RoundedRectangle(cornerRadius: 3)
                                .fill(isDone ? BaldongTheme.accentTeal : (isActive ? BaldongTheme.accentSky : Color(hex: 0xE2E8F0)))
                                .frame(height: 5)
                            Text(isDone ? "✓ \(label)" : label)
                                .font(.system(size: 10.5, weight: isActive || isDone ? .heavy : .medium))
                                .foregroundColor(isDone ? BaldongTheme.accentTealDark : (isActive ? BaldongTheme.accentSkyDark : BaldongTheme.textSecondary))
                                .lineLimit(1)
                                .minimumScaleFactor(0.85)
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 11)
        .background(Color.white)
        .overlay(Divider(), alignment: .bottom)
    }
}

// MARK: - 공용 섹션 카드 & 입력 필드
private struct BookingSectionCard<Content: View>: View {
    @ViewBuilder let content: () -> Content

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            content()
        }
        .baldongCard(borderColor: BaldongTheme.warmBrown, cornerRadius: 14, padding: 14)
    }
}

private struct BookingOutlinedField: View {
    let label: String
    let placeholder: String
    @Binding var text: String
    var keyboard: UIKeyboardType = .default

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(label)
                .font(.system(size: 11.5, weight: .bold))
                .foregroundColor(BaldongTheme.textBody)
            TextField(placeholder, text: $text)
                .font(.system(size: 13))
                .keyboardType(keyboard)
                .padding(10)
                .background(BaldongTheme.softCardBg)
                .cornerRadius(10)
                .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))
        }
    }
}

// MARK: - Step 1 컨테이너: 기본 예약 (트림 3분할 · 아이/주소 요약 · 병원/거리 · 날짜/시간)
private struct BookingStep1View: View {
    @ObservedObject var form: BookingFormModel

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            BookingStep1TrimCardView(form: form)
            BookingStep1PetAddressCardView(form: form)
            BookingStep1HospitalDistanceCardView(form: form)
            BookingStep1ScheduleCardView(form: form)
        }
    }
}

// MARK: - Step 1-1: 서비스 트림 3분할 선택 카드
private struct BookingStep1TrimCardView: View {
    @ObservedObject var form: BookingFormModel

    var body: some View {
        BookingSectionCard {
            HStack {
                Text("1. 동행 서비스 선택")
                    .font(.system(size: 13.5, weight: .heavy))
                    .foregroundColor(BaldongTheme.textPrimary)
                Spacer()
                Text("왕복 10km 무료")
                    .font(.system(size: 10.5, weight: .bold))
                    .foregroundColor(BaldongTheme.accentTealDark)
                    .padding(.horizontal, 7)
                    .padding(.vertical, 3)
                    .background(Color(hex: 0xECFDF5))
                    .cornerRadius(6)
            }

            HStack(spacing: 8) {
                trimOptionCard(
                    trim: .reserved,
                    emoji: "📅",
                    title: "예약 진료",
                    price: "35,000원",
                    badge: "추천",
                    activeColor: BaldongTheme.accentSky,
                    activeBg: BaldongTheme.softSkyBg
                )
                trimOptionCard(
                    trim: .walkIn,
                    emoji: "🚗",
                    title: "당일 미예약",
                    price: "42,000원",
                    badge: "현장접수",
                    activeColor: BaldongTheme.accentAmber,
                    activeBg: BaldongTheme.softAmberBg
                )
                trimOptionCard(
                    trim: .emergency,
                    emoji: "🚨",
                    title: "긴급 출동",
                    price: "59,000원",
                    badge: "최우선",
                    activeColor: BaldongTheme.accentRed,
                    activeBg: BaldongTheme.softRedBg
                )
            }
        }
    }

    private func trimOptionCard(
        trim: ServiceTrim,
        emoji: String,
        title: String,
        price: String,
        badge: String,
        activeColor: Color,
        activeBg: Color
    ) -> some View {
        let sel = form.selectedTrim == trim
        return Button(action: {
            form.selectedTrim = trim
            if trim == .reserved {
                form.ensurePickupBeforeHospitalTime()
            }
        }) {
            VStack(spacing: 4) {
                Text(badge)
                    .font(.system(size: 9.5, weight: .heavy))
                    .foregroundColor(sel ? .white : activeColor)
                    .padding(.horizontal, 6)
                    .padding(.vertical, 2)
                    .background(sel ? activeColor : activeBg)
                    .cornerRadius(6)
                Text("\(emoji) \(title)")
                    .font(.system(size: 11.5, weight: .heavy))
                    .foregroundColor(sel ? activeColor : BaldongTheme.textPrimary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.82)
                Text(price)
                    .font(.system(size: 12.5, weight: .heavy))
                    .foregroundColor(sel ? BaldongTheme.textPrimary : BaldongTheme.textSecondary)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 10)
            .padding(.horizontal, 4)
            .background(sel ? activeBg : BaldongTheme.softCardBg)
            .cornerRadius(12)
            .overlay(
                RoundedRectangle(cornerRadius: 12)
                    .stroke(sel ? activeColor : BaldongTheme.softSlateBorder, lineWidth: sel ? 2 : 1)
            )
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Step 1-2: 아이 · 픽업 주소 자동 입력 요약 카드 (+ 2마리 동반 원터치 · 변경 펼침)
private struct BookingStep1PetAddressCardView: View {
    @EnvironmentObject private var store: BaldongAppStore
    @ObservedObject var form: BookingFormModel

    var body: some View {
        let petEmoji = form.species == "고양이" ? "🐱" : "🐶"
        let displayPet = form.petName.trimmingCharacters(in: .whitespaces).isEmpty ? "반려동물 정보 입력 필요" : form.petName
        let displayAddr = "\(form.pickupAddress) \(form.detailAddress)".trimmingCharacters(in: .whitespacesAndNewlines)
        let extraMultiWon = form.selectedTrim == .emergency ? "25,000원" : "15,000원"
        let weightExtra = BookingPricingEngine.weightSurcharge(for: form.petWeightKg)

        BookingSectionCard {
            // 상단 자동 요약 헤더
            HStack(alignment: .center, spacing: 8) {
                VStack(alignment: .leading, spacing: 3) {
                    HStack(spacing: 5) {
                        Text("2. 아이 · 픽업 위치")
                            .font(.system(size: 13.5, weight: .heavy))
                            .foregroundColor(BaldongTheme.textPrimary)
                        if form.effectivePetCount >= 2 {
                            Text("\(form.effectivePetCount)마리 동반")
                                .font(.system(size: 9.5, weight: .heavy))
                                .foregroundColor(.white)
                                .padding(.horizontal, 6)
                                .padding(.vertical, 2)
                                .background(BaldongTheme.accentTeal)
                                .cornerRadius(5)
                        }
                    }
                    Text("\(petEmoji) \(displayPet) (\(form.species) · \(form.petWeightText.isEmpty ? "4.5" : form.petWeightText)kg)")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(form.petName.trimmingCharacters(in: .whitespaces).isEmpty ? BaldongTheme.accentRed : BaldongTheme.accentSkyDark)
                        .lineLimit(1)
                    Text(displayAddr.isEmpty ? "📍 자택 픽업 주소를 검색해 주세요 (필수)" : "📍 \(displayAddr)")
                        .font(.system(size: 11.5))
                        .foregroundColor(displayAddr.isEmpty ? BaldongTheme.accentRed : BaldongTheme.textSecondary)
                        .lineLimit(1)
                }

                Spacer(minLength: 4)

                Button(action: {
                    withAnimation(.easeInOut(duration: 0.2)) {
                        form.isPetAddressExpanded.toggle()
                    }
                }) {
                    Text(form.isPetAddressExpanded ? "접기 ▴" : "변경 ›")
                        .font(.system(size: 11.5, weight: .bold))
                        .foregroundColor(BaldongTheme.accentSkyDark)
                        .padding(.horizontal, 9)
                        .padding(.vertical, 5)
                        .background(BaldongTheme.softSkyBg)
                        .cornerRadius(8)
                        .overlay(RoundedRectangle(cornerRadius: 8).stroke(BaldongTheme.softSkyBorder, lineWidth: 1))
                }
                .buttonStyle(.plain)
            }

            // 인라인 다둥이 토글 + 등록된 반려동물 원터치 칩
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    Button(action: {
                        form.isMultiPetCombo.toggle()
                        if form.isMultiPetCombo {
                            form.multiPetCount = max(2, form.selectedPetIds.count)
                        } else {
                            form.multiPetCount = 1
                            if form.selectedPetIds.count > 1,
                               let keepId = store.pets.first(where: { form.selectedPetIds.contains($0.id) })?.id ?? form.selectedPetIds.first {
                                form.selectedPetIds = [keepId]
                                form.syncSelectedPetsInfo(from: store)
                            }
                        }
                    }) {
                        Text(form.isMultiPetCombo ? "✓ 2마리 동반 (+\(extraMultiWon))" : "+ 2마리 동반 (+\(extraMultiWon))")
                            .font(.system(size: 11, weight: .bold))
                            .padding(.horizontal, 10)
                            .padding(.vertical, 6)
                            .background(form.isMultiPetCombo ? BaldongTheme.accentTeal : Color(hex: 0xF0FDFA))
                            .foregroundColor(form.isMultiPetCombo ? .white : BaldongTheme.accentTealDark)
                            .cornerRadius(14)
                            .overlay(RoundedRectangle(cornerRadius: 14).stroke(BaldongTheme.accentTeal, lineWidth: 1))
                    }
                    .buttonStyle(.plain)

                    ForEach(store.pets) { pet in
                        let chosen = form.selectedPetIds.contains(pet.id)
                        Button(action: {
                            if chosen && form.selectedPetIds.count > 1 {
                                form.selectedPetIds.remove(pet.id)
                            } else {
                                form.selectedPetIds.insert(pet.id)
                            }
                            form.isMultiPetCombo = form.selectedPetIds.count >= 2
                            form.multiPetCount = max(2, form.selectedPetIds.count)
                            form.syncSelectedPetsInfo(from: store)
                        }) {
                            Text("\(pet.emoji) \(pet.name)")
                                .font(.system(size: 11, weight: .bold))
                                .padding(.horizontal, 10)
                                .padding(.vertical, 6)
                                .background(chosen ? BaldongTheme.accentSky : BaldongTheme.softCardBg)
                                .foregroundColor(chosen ? .white : BaldongTheme.textPrimary)
                                .cornerRadius(14)
                                .overlay(RoundedRectangle(cornerRadius: 14).stroke(chosen ? BaldongTheme.accentSkyDark : BaldongTheme.softSlateBorder, lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                    }
                }
            }

            if weightExtra > 0 {
                Text("⚖️ 체중 추가 적용: \(BookingPricingEngine.weightSurchargeLabel(for: form.petWeightKg))")
                    .font(.system(size: 10.5, weight: .bold))
                    .foregroundColor(BaldongTheme.accentAmberDark)
            }

            // 펼침 영역: 아이 / 보호자 / 픽업 주소 상세 편집
            if form.isPetAddressExpanded {
                Divider()

                HStack(spacing: 8) {
                    speciesChip("🐶 강아지", value: "강아지")
                    speciesChip("🐱 고양이", value: "고양이")
                }

                BookingOutlinedField(label: "반려동물 이름", placeholder: "예: 초코", text: $form.petName)

                HStack(spacing: 8) {
                    BookingOutlinedField(label: "보호자 실명", placeholder: "예: 홍길동", text: $form.ownerName)
                    BookingOutlinedField(label: "몸무게 (kg)", placeholder: "예: 4.5", text: $form.petWeightText, keyboard: .decimalPad)
                }

                Text("⚖️ 체중 구간 적용: \(BookingPricingEngine.weightSurchargeLabel(for: form.petWeightKg))")
                    .font(.system(size: 10.5, weight: .semibold))
                    .foregroundColor(weightExtra > 0 ? BaldongTheme.accentAmber : BaldongTheme.accentGreenDark)

                BookingOutlinedField(label: "보호자 연락처", placeholder: "010-0000-0000", text: $form.ownerPhone, keyboard: .phonePad)

                HStack {
                    Text("📍 자택 픽업 주소")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(BaldongTheme.textPrimary)
                    Spacer()
                    if !form.pickupAddress.trimmingCharacters(in: .whitespaces).isEmpty {
                        let isFav = store.favoriteAddresses.contains(form.pickupAddress.trimmingCharacters(in: .whitespaces))
                        Button(action: { store.toggleFavoriteAddress(form.pickupAddress) }) {
                            Text(isFav ? "⭐ 단골 저장됨" : "☆ 즐겨찾기 저장")
                                .font(.system(size: 10.5, weight: .bold))
                                .foregroundColor(isFav ? BaldongTheme.accentAmber : BaldongTheme.accentSky)
                                .padding(.horizontal, 7)
                                .padding(.vertical, 3)
                                .background(isFav ? BaldongTheme.softAmberBg : BaldongTheme.softSkyBg)
                                .cornerRadius(6)
                        }
                        .buttonStyle(.plain)
                    }
                }

                if !store.favoriteAddresses.isEmpty {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 6) {
                            ForEach(store.favoriteAddresses, id: \.self) { favAddr in
                                let sel = form.pickupAddress == favAddr
                                Button(action: {
                                    form.pickupAddress = favAddr
                                    form.geocodePickupAddress(favAddr)
                                }) {
                                    Text("⭐ \(favAddr)")
                                        .font(.system(size: 11, weight: .semibold))
                                        .lineLimit(1)
                                        .padding(.horizontal, 9)
                                        .padding(.vertical, 6)
                                        .background(sel ? BaldongTheme.accentAmber : BaldongTheme.softAmberBg)
                                        .foregroundColor(sel ? .white : BaldongTheme.accentAmberDark)
                                        .cornerRadius(14)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }

                HStack(spacing: 8) {
                    TextField("도로명 주소를 검색하거나 입력하세요", text: $form.pickupAddress)
                        .font(.system(size: 13))
                        .padding(11)
                        .background(BaldongTheme.softCardBg)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))
                        .onSubmit { form.geocodePickupAddress(form.pickupAddress) }

                    Button(action: { form.showAddressSearch = true }) {
                        Text("🔍\n주소검색")
                            .font(.system(size: 11, weight: .bold))
                            .multilineTextAlignment(.center)
                            .foregroundColor(.white)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 7)
                            .background(BaldongTheme.accentSky)
                            .cornerRadius(10)
                    }
                    .buttonStyle(.plain)
                }

                BookingOutlinedField(label: "상세 주소 (동/호수/공동현관)", placeholder: "예: 101동 1203호", text: $form.detailAddress)
            }
        }
    }

    private func speciesChip(_ label: String, value: String) -> some View {
        let sel = form.species == value
        return Button(action: { form.species = value }) {
            Text(label)
                .font(.system(size: 12.5, weight: .bold))
                .frame(maxWidth: .infinity)
                .padding(.vertical, 9)
                .background(sel ? BaldongTheme.accentSky : BaldongTheme.softCardBg)
                .foregroundColor(sel ? .white : BaldongTheme.textPrimary)
                .cornerRadius(10)
                .overlay(RoundedRectangle(cornerRadius: 10).stroke(sel ? BaldongTheme.accentSkyDark : BaldongTheme.softSlateBorder, lineWidth: 1))
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Step 1-3: 동물병원 선택 & 왕복 거리 요금 카드 (≤10km 민트 / >10km 오렌지 강조 + 산식)
private struct BookingStep1HospitalDistanceCardView: View {
    @EnvironmentObject private var store: BaldongAppStore
    @ObservedObject var form: BookingFormModel

    var body: some View {
        let primaryName = form.resolvedPrimaryHospitalName(from: store)
        let otherFavorites = store.favoriteHospitals.filter { fav in
            !fav.isEmpty && fav.caseInsensitiveCompare(primaryName) != .orderedSame
        }
        let est = form.distanceEstimate
        let isOverDistance = (est?.surchargeWon ?? 0) > 0
        let sectionTitle: String = {
            switch form.selectedTrim {
            case .emergency: return "3. 이송 희망 동물병원"
            case .reserved: return "3. 예약 완료 동물병원"
            case .walkIn: return "3. 방문 희망 동물병원"
            }
        }()

        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text(sectionTitle)
                    .font(.system(size: 13.5, weight: .heavy))
                    .foregroundColor(BaldongTheme.textPrimary)
                Spacer()
                if let h = form.selectedHospital {
                    let isFav = store.favoriteHospitals.contains(h.name)
                    Button(action: { store.toggleFavoriteHospital(h.name) }) {
                        Text(isFav ? "⭐ 단골 병원" : "☆ 단골 등록")
                            .font(.system(size: 10.5, weight: .bold))
                            .foregroundColor(isFav ? BaldongTheme.accentAmber : BaldongTheme.accentSky)
                            .padding(.horizontal, 7)
                            .padding(.vertical, 3)
                            .background(isFav ? BaldongTheme.softAmberBg : BaldongTheme.softSkyBg)
                            .cornerRadius(6)
                    }
                    .buttonStyle(.plain)
                }
            }

            // 주 이용 병원 / 단골 병원 빠른 선택 칩
            if !primaryName.isEmpty || !otherFavorites.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 6) {
                        if !primaryName.isEmpty {
                            let isPrimarySel = (form.selectedHospital?.name.caseInsensitiveCompare(primaryName) == .orderedSame)
                                || (form.selectedHospital?.name.localizedCaseInsensitiveContains(primaryName) == true)
                            Button(action: {
                                if let found = store.findHospital(named: primaryName) {
                                    form.selectedHospital = found
                                    store.showToast("⭐ 주 이용 병원 [\(found.name)] 선택 완료!")
                                } else {
                                    form.showHospitalPicker = true
                                }
                            }) {
                                Text("⭐ 주 이용: \(primaryName)")
                                    .font(.system(size: 11, weight: .bold))
                                    .lineLimit(1)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    .background(isPrimarySel ? BaldongTheme.accentAmber : BaldongTheme.softAmberBg)
                                    .foregroundColor(isPrimarySel ? .white : BaldongTheme.accentAmberDark)
                                    .cornerRadius(14)
                                    .overlay(RoundedRectangle(cornerRadius: 14).stroke(BaldongTheme.accentAmber, lineWidth: 1))
                            }
                            .buttonStyle(.plain)
                        }
                        ForEach(otherFavorites, id: \.self) { favName in
                            let sel = form.selectedHospital?.name == favName
                            Button(action: {
                                if let found = store.findHospital(named: favName) {
                                    form.selectedHospital = found
                                }
                            }) {
                                Text("⭐ \(favName)")
                                    .font(.system(size: 11, weight: .semibold))
                                    .lineLimit(1)
                                    .padding(.horizontal, 9)
                                    .padding(.vertical, 6)
                                    .background(sel ? BaldongTheme.accentAmber : BaldongTheme.softAmberBg)
                                    .foregroundColor(sel ? .white : BaldongTheme.accentAmberDark)
                                    .cornerRadius(14)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
            }

            // 병원 선택 메인 버튼
            Button(action: { form.showHospitalPicker = true }) {
                HStack(spacing: 8) {
                    VStack(alignment: .leading, spacing: 3) {
                        HStack(spacing: 6) {
                            Text(form.selectedHospital != nil ? "🏥 \(form.selectedHospital!.name)" : "🏥 동물병원 리스트에서 선택 (필수)")
                                .font(.system(size: 13.5, weight: .heavy))
                                .foregroundColor(form.selectedHospital != nil ? BaldongTheme.textPrimary : BaldongTheme.accentSky)
                                .lineLimit(1)
                            if let h = form.selectedHospital {
                                Text(h.is24Hour ? "24시" : "일반")
                                    .font(.system(size: 9.5, weight: .heavy))
                                    .foregroundColor(.white)
                                    .padding(.horizontal, 5)
                                    .padding(.vertical, 2)
                                    .background(h.is24Hour ? BaldongTheme.accentRed : BaldongTheme.accentSky)
                                    .cornerRadius(4)
                            }
                        }
                        Text(form.selectedHospital?.address ?? "터치하여 구별·24시·거리순 병원 리스트에서 선택하세요")
                            .font(.system(size: 11))
                            .foregroundColor(BaldongTheme.textSecondary)
                            .lineLimit(1)
                    }
                    Spacer()
                    Text(form.selectedHospital != nil ? "변경 ›" : "선택 ➔")
                        .font(.system(size: 11.5, weight: .bold))
                        .foregroundColor(isOverDistance ? Color(hex: 0xC2410C) : BaldongTheme.accentSkyDark)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 5)
                        .background(isOverDistance ? Color(hex: 0xFFEDD5) : Color(hex: 0xE0F2FE))
                        .cornerRadius(7)
                }
                .padding(11)
                .background(Color.white)
                .cornerRadius(11)
                .overlay(RoundedRectangle(cornerRadius: 11).stroke(isOverDistance ? Color(hex: 0xFDBA74) : BaldongTheme.softSkyBorder, lineWidth: 1.2))
            }
            .buttonStyle(.plain)

            // 왕복 거리 & 거리 추가금 실시간 배너 (≤10km 민트 무료 / >10km 카카오내비 웜 앰버 강조 + 사전 확정 정찰제)
            if let est = est {
                let kmStr = String(format: "%.1f", est.roundTripKm)
                let excessKm = max(0.0, est.roundTripKm - 10.0)
                let badgeText = est.isRealNavi ? "🚕 카카오내비 실도로 · 사전 확정" : "📏 오프라인 추정 · 예약 시 확정"
                if est.surchargeWon > 0 {
                    VStack(alignment: .leading, spacing: 7) {
                        HStack(spacing: 6) {
                            Text(badgeText)
                                .font(.system(size: 10, weight: .heavy))
                                .foregroundColor(Color(hex: 0xFEE500))
                                .padding(.horizontal, 8)
                                .padding(.vertical, 3.5)
                                .background(Color(hex: 0x191919))
                                .clipShape(Capsule())
                            Spacer()
                            Text("거리 +\(BaldongTheme.formatWon(est.surchargeWon)) 확정")
                                .font(.system(size: 11.5, weight: .heavy))
                                .foregroundColor(Color(hex: 0x92400E))
                        }
                        HStack(alignment: .firstTextBaseline) {
                            Text("왕복 \(kmStr)km (편도 \(String(format: "%.1f", est.oneWayKm))km · 약 \(est.estimatedOneWayMinutes)분)")
                                .font(.system(size: 12.5, weight: .heavy))
                                .foregroundColor(Color(hex: 0x78350F))
                            Spacer()
                        }
                        Text("기본 10.0km 무료 · 초과 \(String(format: "%.1f", excessKm))km × 850원 = +\(BaldongTheme.formatWon(est.surchargeWon))")
                            .font(.system(size: 11, weight: .bold))
                            .foregroundColor(Color(hex: 0xB45309))
                        VStack(alignment: .leading, spacing: 3) {
                            Text("✓ 운행 중 교통체증·우회 추가 거리요금 0원")
                                .font(.system(size: 10.5, weight: .semibold))
                                .foregroundColor(Color(hex: 0x166534))
                            Text("✓ 부산·양산 유료도로 통행료 0원 (회사 부담)")
                                .font(.system(size: 10.5, weight: .semibold))
                                .foregroundColor(Color(hex: 0x166534))
                        }
                        .padding(.horizontal, 9)
                        .padding(.vertical, 7)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(Color.white)
                        .cornerRadius(8)
                        .overlay(RoundedRectangle(cornerRadius: 8).stroke(Color(hex: 0xFDE68A), lineWidth: 1))
                    }
                    .padding(11)
                    .background(Color(hex: 0xFFFBEB))
                    .cornerRadius(11)
                    .overlay(RoundedRectangle(cornerRadius: 11).stroke(Color(hex: 0xF59E0B), lineWidth: 1.3))
                } else {
                    HStack(spacing: 6) {
                        Text("\(est.isRealNavi ? "🚕 카카오내비" : "📏 예상") 왕복 약 \(kmStr)km · 무료")
                            .font(.system(size: 12, weight: .heavy))
                            .foregroundColor(Color(hex: 0x047857))
                        Spacer()
                        Text("10km 이내 · 통행료 0원")
                            .font(.system(size: 10.5, weight: .bold))
                            .foregroundColor(Color(hex: 0x059669))
                    }
                    .padding(.horizontal, 11)
                    .padding(.vertical, 8)
                    .background(Color(hex: 0xECFDF5))
                    .cornerRadius(10)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(Color(hex: 0x6EE7B7), lineWidth: 1))
                }
            }

            // 경로 지도 접기/펼치기 (원하는 경우에만 한국어 Leaflet 지도 즉시 확인)
            if let h = form.selectedHospital {
                HStack {
                    Button(action: {
                        withAnimation(.easeInOut(duration: 0.2)) {
                            form.showRouteMapPreview.toggle()
                        }
                    }) {
                        Text(form.showRouteMapPreview ? "🗺️ 경로 지도 접기 ▴" : "🗺️ 픽업지 ↔ 병원 경로 지도 보기 ▾")
                            .font(.system(size: 11, weight: .bold))
                            .foregroundColor(BaldongTheme.accentSkyDark)
                    }
                    .buttonStyle(.plain)
                    Spacer()
                    Button(action: { form.showExpandedRouteMap = true }) {
                        Text("전체화면 ⤢")
                            .font(.system(size: 10.5, weight: .bold))
                            .foregroundColor(.white)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 4)
                            .background(BaldongTheme.accentSky)
                            .cornerRadius(6)
                    }
                    .buttonStyle(.plain)
                }

                if form.showRouteMapPreview {
                    BaldongLeafletMapView(
                        bookedHospitalName: h.name,
                        homeLat: form.pickupLat,
                        homeLng: form.pickupLng,
                        homeAddress: form.pickupAddress.isEmpty ? "자택 픽업지" : form.pickupAddress,
                        centerLat: (form.pickupLat + h.lat) / 2.0,
                        centerLng: (form.pickupLng + h.lng) / 2.0,
                        zoomLevel: 12,
                        filterMode: .hospitalOnly,
                        showFilterBar: false
                    )
                    .frame(height: 175)
                    .cornerRadius(11)
                    .overlay(RoundedRectangle(cornerRadius: 11).stroke(BaldongTheme.softSkyBorder, lineWidth: 1))
                }
            }
        }
        .padding(14)
        .background(isOverDistance ? Color(hex: 0xFFF7ED) : Color.white)
        .cornerRadius(14)
        .overlay(
            RoundedRectangle(cornerRadius: 14)
                .stroke(isOverDistance ? Color(hex: 0xFB923C) : BaldongTheme.warmBrown, lineWidth: isOverDistance ? 1.8 : 1)
        )
    }
}

// MARK: - Step 1-4: 날짜 칩 & 2열 시각 선택 카드
private struct BookingStep1ScheduleCardView: View {
    @ObservedObject var form: BookingFormModel

    var body: some View {
        BookingSectionCard {
            HStack {
                Text("4. 방문 날짜 · 픽업 시각")
                    .font(.system(size: 13.5, weight: .heavy))
                    .foregroundColor(BaldongTheme.textPrimary)
                Spacer()
                Text("09:00~19:00 운영")
                    .font(.system(size: 10.5, weight: .semibold))
                    .foregroundColor(BaldongTheme.textSecondary)
            }

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(form.dateOptions) { opt in
                        let sel = form.selectedDateIndex == opt.id
                        Button(action: { form.selectedDateIndex = opt.id }) {
                            Text(opt.chipTitle)
                                .font(.system(size: 11.5, weight: sel ? .bold : .medium))
                                .padding(.horizontal, 10)
                                .padding(.vertical, 7)
                                .background(sel ? BaldongTheme.accentSky : BaldongTheme.softCardBg)
                                .foregroundColor(sel ? .white : (opt.isWeekend ? BaldongTheme.accentRed : BaldongTheme.textPrimary))
                                .cornerRadius(14)
                                .overlay(RoundedRectangle(cornerRadius: 14).stroke(sel ? BaldongTheme.accentSkyDark : BaldongTheme.softSlateBorder, lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                    }
                }
            }

            // 2열 시각 선택 (예약 진료: 병원 예약 시각 + 가드 자택 픽업)
            HStack(spacing: 8) {
                if form.selectedTrim == .reserved {
                    Button(action: { form.showHospitalTimeSheet = true }) {
                        VStack(alignment: .leading, spacing: 3) {
                            Text("🏥 병원 예약 시각")
                                .font(.system(size: 10.5, weight: .bold))
                                .foregroundColor(BaldongTheme.accentTealDark)
                            HStack {
                                Text(form.selectedHospitalSlot)
                                    .font(.system(size: 13.5, weight: .heavy))
                                    .foregroundColor(BaldongTheme.textPrimary)
                                Spacer()
                                Text("▾")
                                    .font(.system(size: 12, weight: .bold))
                                    .foregroundColor(BaldongTheme.accentTealDark)
                            }
                        }
                        .padding(11)
                        .frame(maxWidth: .infinity)
                        .background(Color(hex: 0xF0FDFA))
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.accentTealLight, lineWidth: 1.2))
                    }
                    .buttonStyle(.plain)
                }

                Button(action: { form.showPickupTimeSheet = true }) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text("🚗 가드 자택 픽업")
                            .font(.system(size: 10.5, weight: .bold))
                            .foregroundColor(BaldongTheme.accentSkyDark)
                        HStack {
                            Text(form.selectedPickupSlot)
                                .font(.system(size: 13.5, weight: .heavy))
                                .foregroundColor(BaldongTheme.accentSkyDark)
                            Spacer()
                            Text("▾")
                                .font(.system(size: 12, weight: .bold))
                                .foregroundColor(BaldongTheme.accentSkyDark)
                        }
                    }
                    .padding(11)
                    .frame(maxWidth: .infinity)
                    .background(BaldongTheme.softSkyBg)
                    .cornerRadius(10)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSkyBorder, lineWidth: 1.2))
                }
                .buttonStyle(.plain)
            }

            if let warn = form.scheduleValidationWarning {
                HStack(spacing: 6) {
                    Text("⚠️").font(.system(size: 13))
                    Text(warn)
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(BaldongTheme.accentRed)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .padding(9)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(BaldongTheme.softRedBg)
                .cornerRadius(9)
                .overlay(RoundedRectangle(cornerRadius: 9).stroke(BaldongTheme.softRedBorder, lineWidth: 1))
            } else if form.selectedTrim == .reserved {
                Text("✓ 병원 예약 시각(\(form.selectedHospitalSlot)) 이전 자택 픽업 일정으로 확인되었습니다.")
                    .font(.system(size: 10.5, weight: .semibold))
                    .foregroundColor(BaldongTheme.accentTealDark)
            }
        }
    }
}

// MARK: - Step 2 컨테이너: 출입 방식 & 케어 옵션
private struct BookingStep2OptionsView: View {
    @ObservedObject var form: BookingFormModel

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            // 왕복 10km 초과 시 Step 2 상단 카카오내비 웜 앰버 거리 요약 스트립
            if let est = form.distanceEstimate, est.surchargeWon > 0 {
                let kmStr = String(format: "%.1f", est.roundTripKm)
                let excessKm = String(format: "%.1f", max(0.0, est.roundTripKm - 10.0))
                HStack(spacing: 8) {
                    Text("🚕")
                    VStack(alignment: .leading, spacing: 2) {
                        Text("카카오내비 왕복 \(kmStr)km · 거리 초과금 +\(BaldongTheme.formatWon(est.surchargeWon)) 사전 확정")
                            .font(.system(size: 11.5, weight: .heavy))
                            .foregroundColor(Color(hex: 0x92400E))
                        Text("기본 10km 무료 · 초과 \(excessKm)km × 850원 (추가 거리요금·시내 통행료 0원)")
                            .font(.system(size: 10.5, weight: .medium))
                            .foregroundColor(Color(hex: 0xB45309))
                    }
                    Spacer()
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 9)
                .background(Color(hex: 0xFFFBEB))
                .cornerRadius(11)
                .overlay(RoundedRectangle(cornerRadius: 11).stroke(Color(hex: 0xF59E0B), lineWidth: 1.2))
            }

            BookingStep2EntryCardView(form: form)
            BookingStep2WaitingCardView(form: form)
            BookingStep2DetailAccordionsView(form: form)
        }
    }
}

// MARK: - Step 2-1: 자택 안심 출입 방식 (동적 펼침)
private struct BookingStep2EntryCardView: View {
    @ObservedObject var form: BookingFormModel

    private let entryChips: [(label: String, value: String)] = [
        ("직접 배웅", "보호자 자택 상주"),
        ("도어락 비번", "🔑 도어락 비밀번호"),
        ("스마트키", "📱 스마트키 / 블루투스"),
        ("경비실", "📦 경비실 / 열쇠보관함")
    ]

    var body: some View {
        BookingSectionCard {
            HStack {
                Text("1. 자택 출입 방식")
                    .font(.system(size: 13.5, weight: .heavy))
                    .foregroundColor(BaldongTheme.textPrimary)
                Spacer()
                Text("🔒 AES-256 자동 파기")
                    .font(.system(size: 10, weight: .bold))
                    .foregroundColor(BaldongTheme.accentGreenDark)
                    .padding(.horizontal, 7)
                    .padding(.vertical, 3)
                    .background(BaldongTheme.softGreenBg)
                    .cornerRadius(6)
            }

            HStack(spacing: 6) {
                ForEach(entryChips, id: \.value) { chip in
                    let sel = form.homeEntryType == chip.value
                    Button(action: {
                        if chip.value.contains("도어락") {
                            if !form.doorlockLiabilityAgreed || !form.hasDoorlockSignature {
                                form.showDoorlockAgreementSheet = true
                            } else {
                                form.homeEntryType = chip.value
                            }
                        } else {
                            form.homeEntryType = chip.value
                        }
                    }) {
                        Text(chip.label)
                            .font(.system(size: 11.5, weight: sel ? .heavy : .semibold))
                            .lineLimit(1)
                            .minimumScaleFactor(0.8)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 9)
                            .background(sel ? BaldongTheme.accentSky : BaldongTheme.softCardBg)
                            .foregroundColor(sel ? .white : BaldongTheme.textPrimary)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(sel ? BaldongTheme.accentSkyDark : BaldongTheme.softSlateBorder, lineWidth: sel ? 1.6 : 1))
                    }
                    .buttonStyle(.plain)
                }
            }

            if form.homeEntryType.contains("도어락") {
                let isSigned = form.doorlockLiabilityAgreed && form.hasDoorlockSignature
                HStack(spacing: 8) {
                    Text(isSigned ? "✅ 도어락 보안 유의사항 동의 · 전자서명 완료" : "⚠️ 도어락 보안 유의사항 동의 및 전자서명 필요")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(isSigned ? BaldongTheme.accentGreenDark : BaldongTheme.accentRed)
                        .lineLimit(2)
                    Spacer(minLength: 4)
                    Button(action: { form.showDoorlockAgreementSheet = true }) {
                        Text(isSigned ? "서명 확인" : "동의·서명")
                            .font(.system(size: 11, weight: .heavy))
                            .foregroundColor(BaldongTheme.accentSkyDark)
                    }
                    .buttonStyle(.plain)
                }
                .padding(.horizontal, 10)
                .padding(.vertical, 8)
                .background(isSigned ? BaldongTheme.softGreenBg : BaldongTheme.softRedBg)
                .cornerRadius(10)
                .overlay(RoundedRectangle(cornerRadius: 10).stroke(isSigned ? BaldongTheme.softGreenBorder : BaldongTheme.softRedBorder, lineWidth: 1))

                VStack(alignment: .leading, spacing: 4) {
                    Text("🏢 공동현관 비밀번호 (선택)")
                        .font(.system(size: 11.5, weight: .bold))
                        .foregroundColor(BaldongTheme.textBody)
                    HStack {
                        if form.isLobbyPasswordVisible {
                            TextField("예: #1234* 또는 경비실 호출", text: $form.lobbyPassword)
                                .font(.system(size: 13))
                        } else {
                            SecureField("예: #1234* 또는 경비실 호출", text: $form.lobbyPassword)
                                .font(.system(size: 13))
                        }
                        Button(action: { form.isLobbyPasswordVisible.toggle() }) {
                            Text(form.isLobbyPasswordVisible ? "👁️" : "🔒").font(.system(size: 16))
                        }
                    }
                    .padding(10)
                    .background(BaldongTheme.softCardBg)
                    .cornerRadius(10)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))
                }

                VStack(alignment: .leading, spacing: 4) {
                    Text("🔑 자택 도어락 비밀번호 (필수)")
                        .font(.system(size: 11.5, weight: .bold))
                        .foregroundColor(BaldongTheme.textBody)
                    HStack {
                        if form.isPasswordVisible {
                            TextField("예: 5678* (일회용 임시 비밀번호 권장)", text: $form.doorlockPassword)
                                .font(.system(size: 13))
                        } else {
                            SecureField("예: 5678* (일회용 임시 비밀번호 권장)", text: $form.doorlockPassword)
                                .font(.system(size: 13))
                        }
                        Button(action: { form.isPasswordVisible.toggle() }) {
                            Text(form.isPasswordVisible ? "👁️" : "🔒").font(.system(size: 16))
                        }
                    }
                    .padding(10)
                    .background(BaldongTheme.softCardBg)
                    .cornerRadius(10)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))
                }

                Text("⚠️ 배차 종료 즉시 비밀번호를 변경해 주세요. 입력 정보는 완료 즉시 영구 파기됩니다.")
                    .font(.system(size: 10.5, weight: .bold))
                    .foregroundColor(BaldongTheme.accentRed)
            } else if form.homeEntryType.contains("스마트키") || form.homeEntryType.contains("블루투스") {
                BookingOutlinedField(label: "📱 블루투스 / 스마트키 원패스 연동 안내", placeholder: "예: 아파트 스마트원패스 앱 임시 출입권 공유", text: $form.homeEntryNote)
            } else if form.homeEntryType.contains("경비실") || form.homeEntryType.contains("보관함") {
                BookingOutlinedField(label: "📦 경비실 / 열쇠 보관함 위치 및 비번", placeholder: "예: 101동 경비실에 맡겨둠 / 보관함 #04", text: $form.homeEntryNote)
            } else {
                Text("🏠 가드 도착 시 현관에서 보호자님이 직접 아이를 인계해 주시면 됩니다.")
                    .font(.system(size: 11.5, weight: .medium))
                    .foregroundColor(BaldongTheme.textSecondary)
            }

            Text("🏢 배차 확정 시 가드 차량번호가 즉시 안내되니 아파트 차단기 사전등록에 활용해 주세요.")
                .font(.system(size: 10.5))
                .foregroundColor(Color(hex: 0x1E40AF))
                .padding(.horizontal, 10)
                .padding(.vertical, 7)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(Color(hex: 0xEFF6FF))
                .cornerRadius(8)
        }
    }
}

// MARK: - Step 2-2: 병원 대기시간 안심 패키지 (3열 카드)
private struct BookingStep2WaitingCardView: View {
    @ObservedObject var form: BookingFormModel

    var body: some View {
        BookingSectionCard {
            HStack {
                Text("2. 병원 대기시간 옵션")
                    .font(.system(size: 13.5, weight: .heavy))
                    .foregroundColor(BaldongTheme.textPrimary)
                Spacer()
                Text("기본 30분 무료")
                    .font(.system(size: 10.5, weight: .bold))
                    .foregroundColor(BaldongTheme.accentSkyDark)
                    .padding(.horizontal, 7)
                    .padding(.vertical, 3)
                    .background(BaldongTheme.softSkyBg)
                    .cornerRadius(6)
            }

            HStack(spacing: 8) {
                waitingCard(hours: 0, title: "기본 30분", sub: "무료 포함", price: "+0원")
                waitingCard(hours: 2, title: "총 2시간", sub: "4,000원 절약", price: "+20,000원")
                waitingCard(hours: 3, title: "총 3시간", sub: "5,000원 절약", price: "+35,000원")
            }

            if form.waitingHours > 0 {
                VStack(alignment: .leading, spacing: 3) {
                    Text("⚠️ [필수 환불 불가 고지]")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(BaldongTheme.accentAmberDark)
                    Text("대기시간 안심 패키지는 가드 전담 스케줄을 사전 확보하는 할인 상품으로, 실제 대기가 일찍 종료되어도 미사용 잔여 시간 부분 환불이 불가합니다.")
                        .font(.system(size: 10.5))
                        .foregroundColor(Color(hex: 0x78350F))
                        .lineSpacing(2)
                }
                .padding(10)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(BaldongTheme.softAmberBg)
                .cornerRadius(9)
                .overlay(RoundedRectangle(cornerRadius: 9).stroke(BaldongTheme.softAmberBorder, lineWidth: 1))
            } else {
                Text("💡 대기 패키지 미선택 시 기본 30분 초과분은 현장에서 10분 3,000원 / 30분 8,000원으로 앱 결제 요청이 발송됩니다.")
                    .font(.system(size: 10.5))
                    .foregroundColor(BaldongTheme.textSecondary)
                    .lineSpacing(2)
            }
        }
    }

    private func waitingCard(hours: Int, title: String, sub: String, price: String) -> some View {
        let sel = form.waitingHours == hours
        return Button(action: { form.waitingHours = hours }) {
            VStack(spacing: 4) {
                Text(title)
                    .font(.system(size: 12.5, weight: .heavy))
                    .foregroundColor(sel ? BaldongTheme.accentSkyDark : BaldongTheme.textPrimary)
                Text(sub)
                    .font(.system(size: 10, weight: .semibold))
                    .foregroundColor(sel ? BaldongTheme.accentTealDark : BaldongTheme.textSecondary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
                Text(price)
                    .font(.system(size: 12, weight: .heavy))
                    .foregroundColor(sel ? BaldongTheme.accentSky : BaldongTheme.textBody)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 10)
            .padding(.horizontal, 4)
            .background(sel ? BaldongTheme.softSkyBg : BaldongTheme.softCardBg)
            .cornerRadius(11)
            .overlay(RoundedRectangle(cornerRadius: 11).stroke(sel ? BaldongTheme.accentSky : BaldongTheme.softSlateBorder, lineWidth: sel ? 2 : 1))
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Step 2-3: 접이식 세부 케어 아코디언 3종 (기본 접힘 · 실시간 요약 표시)
private struct BookingStep2DetailAccordionsView: View {
    @ObservedObject var form: BookingFormModel

    private var medicalSummary: String {
        let symCount = form.selectedSymptoms.count
        let symText = symCount > 0 ? " · 증상 \(symCount)건" : ""
        let qText = form.vetQuestion.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "" : " · 질문 작성됨"
        return "\(form.resolvedPurposeSummary) · \(form.selectedDepartment)\(symText)\(qText)"
    }

    private var insuranceSummary: String {
        form.hasPetInsurance ? "\(form.selectedInsuranceCompany) 서류 발급 요청" : "미가입 / 선택 안 함"
    }

    private var careTagSummary: String {
        var parts: [String] = []
        if !form.selectedPetTags.isEmpty { parts.append("태그 \(form.selectedPetTags.count)개") }
        if !form.familyPhone.trimmingCharacters(in: .whitespaces).isEmpty { parts.append("가족 알림 등록") }
        return parts.isEmpty ? "선택 사항 (필요 시 입력)" : parts.joined(separator: " · ")
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            // 아코디언 1: 진료 목적 · 증상 · 수의사 질문
            accordionCard(
                title: "🩺 진료 목적 · 증상 · 수의사 질문",
                summary: medicalSummary,
                isExpanded: $form.isMedicalAccordionExpanded
            ) {
                Text("서비스 이용 목적 (중복 선택)")
                    .font(.system(size: 11.5, weight: .bold))
                    .foregroundColor(BaldongTheme.textBody)
                HStack(spacing: 6) {
                    purposeChip("🩺 병원 진찰", isSelected: $form.isCareSelected)
                    purposeChip("💊 처방약 수령", isSelected: $form.isMedicineSelected)
                }
                purposeChip("💉 수술 및 마취 검사", isSelected: $form.isSurgerySelected)

                Divider()

                Text("희망 진료 과목 / 센터")
                    .font(.system(size: 11.5, weight: .bold))
                    .foregroundColor(BaldongTheme.textBody)
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 6) {
                        ForEach(BookingFormModel.departments, id: \.self) { dept in
                            let sel = form.selectedDepartment == dept
                            Button(action: {
                                if form.selectedDepartment != dept {
                                    form.selectedDepartment = dept
                                    form.selectedSymptoms.removeAll()
                                }
                            }) {
                                Text(dept)
                                    .font(.system(size: 11.5, weight: sel ? .bold : .medium))
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    .background(sel ? BaldongTheme.accentSky : BaldongTheme.softCardBg)
                                    .foregroundColor(sel ? .white : BaldongTheme.textPrimary)
                                    .cornerRadius(14)
                                    .overlay(RoundedRectangle(cornerRadius: 14).stroke(sel ? BaldongTheme.accentSkyDark : BaldongTheme.softSlateBorder, lineWidth: 1))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }

                let symList = BookingFormModel.departmentSymptomsMap[form.selectedDepartment] ?? []
                LazyVGrid(columns: [GridItem(.flexible(), spacing: 6), GridItem(.flexible(), spacing: 6)], spacing: 6) {
                    ForEach(symList, id: \.self) { sym in
                        let checked = form.selectedSymptoms.contains(sym)
                        Button(action: {
                            if checked { form.selectedSymptoms.remove(sym) } else { form.selectedSymptoms.insert(sym) }
                        }) {
                            HStack(spacing: 5) {
                                Image(systemName: checked ? "checkmark.square.fill" : "square")
                                    .font(.system(size: 13))
                                    .foregroundColor(checked ? BaldongTheme.accentAmber : BaldongTheme.textSecondary)
                                Text(sym)
                                    .font(.system(size: 11, weight: checked ? .bold : .medium))
                                    .foregroundColor(BaldongTheme.textPrimary)
                                    .lineLimit(2)
                                    .multilineTextAlignment(.leading)
                                Spacer(minLength: 0)
                            }
                            .padding(.horizontal, 8)
                            .padding(.vertical, 8)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(checked ? Color(hex: 0xFEF08A) : BaldongTheme.softCardBg)
                            .cornerRadius(9)
                            .overlay(RoundedRectangle(cornerRadius: 9).stroke(checked ? BaldongTheme.accentAmber : BaldongTheme.softSlateBorder, lineWidth: checked ? 1.4 : 1))
                        }
                        .buttonStyle(.plain)
                    }
                }

                Divider()

                Text("✍️ 기타 상세 증상 및 요청사항")
                    .font(.system(size: 11.5, weight: .bold))
                    .foregroundColor(BaldongTheme.textBody)
                TextEditor(text: $form.customSymptomNote)
                    .font(.system(size: 12.5))
                    .scrollContentBackground(.hidden)
                    .frame(height: 60)
                    .padding(6)
                    .background(BaldongTheme.softCardBg)
                    .cornerRadius(9)
                    .overlay(RoundedRectangle(cornerRadius: 9).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))

                Text("📝 수의사 사전 진료 질문함")
                    .font(.system(size: 11.5, weight: .bold))
                    .foregroundColor(BaldongTheme.textBody)
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 6) {
                        ForEach(BookingFormModel.vetQuestionSuggestions, id: \.self) { q in
                            Button(action: {
                                if form.vetQuestion.isEmpty {
                                    form.vetQuestion = q
                                } else if !form.vetQuestion.contains(q) {
                                    form.vetQuestion += "\n• \(q)"
                                }
                            }) {
                                Text("+ \(q)")
                                    .font(.system(size: 10.5, weight: .semibold))
                                    .foregroundColor(BaldongTheme.accentTealDark)
                                    .padding(.horizontal, 9)
                                    .padding(.vertical, 6)
                                    .background(Color(hex: 0xF0FDFA))
                                    .cornerRadius(14)
                                    .overlay(RoundedRectangle(cornerRadius: 14).stroke(BaldongTheme.accentTealLight, lineWidth: 1))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
                TextEditor(text: $form.vetQuestion)
                    .font(.system(size: 12.5))
                    .scrollContentBackground(.hidden)
                    .frame(height: 58)
                    .padding(6)
                    .background(BaldongTheme.softCardBg)
                    .cornerRadius(9)
                    .overlay(RoundedRectangle(cornerRadius: 9).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))
            }

            // 아코디언 2: 펫보험 서류 발급 요청
            accordionCard(
                title: "🛡️ 펫보험 서류 발급 요청",
                summary: insuranceSummary,
                isExpanded: $form.isInsuranceAccordionExpanded
            ) {
                Button(action: { form.hasPetInsurance.toggle() }) {
                    HStack(spacing: 8) {
                        Image(systemName: form.hasPetInsurance ? "checkmark.square.fill" : "square")
                            .foregroundColor(form.hasPetInsurance ? BaldongTheme.accentAmber : BaldongTheme.textSecondary)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("🐾 펫보험 가입 중 (진료비 영수증·진단서 필수 요청)")
                                .font(.system(size: 12, weight: .bold))
                                .foregroundColor(BaldongTheme.textPrimary)
                            Text("체크 시 가드가 병원에서 보험 청구용 서류를 발급받아 촬영 전송합니다.")
                                .font(.system(size: 10.5))
                                .foregroundColor(BaldongTheme.textSecondary)
                        }
                        Spacer()
                    }
                    .padding(10)
                    .background(form.hasPetInsurance ? Color(hex: 0xFEF3C7) : BaldongTheme.softCardBg)
                    .cornerRadius(10)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(form.hasPetInsurance ? BaldongTheme.accentAmber : BaldongTheme.softSlateBorder, lineWidth: 1))
                }
                .buttonStyle(.plain)

                if form.hasPetInsurance {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 6) {
                            ForEach(BookingFormModel.insuranceCompanies, id: \.self) { comp in
                                let sel = form.selectedInsuranceCompany == comp
                                Button(action: { form.selectedInsuranceCompany = comp }) {
                                    Text(comp)
                                        .font(.system(size: 11, weight: .bold))
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 6)
                                        .background(sel ? BaldongTheme.accentAmber : Color.white)
                                        .foregroundColor(sel ? .white : BaldongTheme.accentAmberDark)
                                        .cornerRadius(14)
                                        .overlay(RoundedRectangle(cornerRadius: 14).stroke(BaldongTheme.accentAmber, lineWidth: 1))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }
            }

            // 아코디언 3: 아이 성격 태그 · 가족 알림 연락처
            accordionCard(
                title: "🏷️ 아이 성격 태그 · 가족 알림 연락처",
                summary: careTagSummary,
                isExpanded: $form.isCareTagAccordionExpanded
            ) {
                Text("우리 아이 성격 & 케어 주의 태그 (다중 선택)")
                    .font(.system(size: 11.5, weight: .bold))
                    .foregroundColor(BaldongTheme.accentTealDark)

                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 6) {
                        ForEach(BookingFormModel.petTagOptions, id: \.self) { tag in
                            let sel = form.selectedPetTags.contains(tag)
                            Button(action: {
                                if sel { form.selectedPetTags.remove(tag) } else { form.selectedPetTags.insert(tag) }
                            }) {
                                Text(tag)
                                    .font(.system(size: 11.5, weight: sel ? .bold : .medium))
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 7)
                                    .background(sel ? BaldongTheme.accentTeal : BaldongTheme.softCardBg)
                                    .foregroundColor(sel ? .white : BaldongTheme.textBody)
                                    .cornerRadius(16)
                                    .overlay(RoundedRectangle(cornerRadius: 16).stroke(sel ? BaldongTheme.accentTealDark : BaldongTheme.softSlateBorder, lineWidth: 1))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }

                BookingOutlinedField(
                    label: "👨‍👩‍👧‍👦 가족 소식 알림 연락처 (선택)",
                    placeholder: "예: 010-1234-5678 (진행 현황 문자 공유)",
                    text: $form.familyPhone,
                    keyboard: .phonePad
                )
            }
        }
    }

    private func accordionCard<Content: View>(
        title: String,
        summary: String,
        isExpanded: Binding<Bool>,
        @ViewBuilder content: @escaping () -> Content
    ) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Button(action: {
                withAnimation(.easeInOut(duration: 0.2)) {
                    isExpanded.wrappedValue.toggle()
                }
            }) {
                HStack(spacing: 8) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(title)
                            .font(.system(size: 13, weight: .bold))
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text(summary)
                            .font(.system(size: 11))
                            .foregroundColor(BaldongTheme.textSecondary)
                            .lineLimit(1)
                    }
                    Spacer(minLength: 4)
                    Text(isExpanded.wrappedValue ? "접기 ▴" : "펼치기 ▾")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(BaldongTheme.accentSkyDark)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            if isExpanded.wrappedValue {
                Divider()
                content()
            }
        }
        .baldongCard(borderColor: BaldongTheme.warmBrown, cornerRadius: 14, padding: 13)
    }

    private func purposeChip(_ label: String, isSelected: Binding<Bool>) -> some View {
        let sel = isSelected.wrappedValue
        return Button(action: { isSelected.wrappedValue.toggle() }) {
            HStack(spacing: 5) {
                if sel { Text("✓").font(.system(size: 11.5, weight: .heavy)) }
                Text(label).font(.system(size: 12, weight: .bold))
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 9)
            .background(sel ? BaldongTheme.accentSky : BaldongTheme.softCardBg)
            .foregroundColor(sel ? .white : BaldongTheme.textPrimary)
            .cornerRadius(9)
            .overlay(RoundedRectangle(cornerRadius: 9).stroke(sel ? BaldongTheme.accentSkyDark : BaldongTheme.softSlateBorder, lineWidth: 1))
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Step 3 컨테이너 (최종 확인 · 대리 위임 서명 · 결제)
private struct BookingStep3PaymentView: View {
    @ObservedObject var form: BookingFormModel

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            BookingStep2DetailsCardView(form: form)
            BookingStep2VetFeeNoticeView()
            BookingStep2ConsentAndSignatureView(form: form)
            BookingStep2PriceCardView(form: form)
            BookingStep2PaymentMethodView(form: form)
            BookingStep2SafePaymentNoticeView()
        }
    }
}
// MARK: - (기존 Step1 개별 섹션 제거 완료 — 3단계 모듈 뷰로 통합)

private struct BookingStep2DetailsCardView: View {
    @ObservedObject var form: BookingFormModel

    var body: some View {
        let finalHospital = form.selectedHospital?.name ?? "명지24시온누리메디컬센터"
        let reservationTag = form.selectedTrim == .reserved ? "(병원 예약 완료)" : "(당일 현장 접수)"
        let fullAddr = "\(form.pickupAddress) \(form.detailAddress)".trimmingCharacters(in: .whitespacesAndNewlines)
        let purposeStr = form.resolvedPurposeSummary
        let symptomStr = form.selectedSymptoms.isEmpty ? "상세상담" : form.selectedSymptoms.sorted().joined(separator: ", ")

        VStack(alignment: .leading, spacing: 7) {
            HStack(spacing: 6) {
                Text("📋").font(.system(size: 16))
                Text("예약 상세 내역 확인")
                    .font(.system(size: 13.5, weight: .bold))
                    .foregroundColor(BaldongTheme.textPrimary)
            }
            Divider()
            detailBullet("• 동행 서비스: \(form.selectedTrim.rawValue)", color: BaldongTheme.accentSky, bold: true)
            detailBullet("• 대상 아이: \(form.petName) (\(form.species))", color: BaldongTheme.textPrimary, bold: true)
            detailBullet("• 보호자 정보: \(form.ownerName) (\(form.ownerPhone))", color: BaldongTheme.accentSlate)
            detailBullet("• 방문 병원: \(finalHospital) \(reservationTag)", color: BaldongTheme.textPrimary, bold: true)
            detailBullet("• 픽업 일시: \(form.formattedBookingDateTime)", color: BaldongTheme.accentSky, bold: true)
            if form.selectedTrim == .reserved {
                detailBullet("• 병원 진료 예약 시각: \(form.selectedHospitalSlot)", color: BaldongTheme.accentTealDark, bold: true)
            }
            detailBullet("• 픽업 위치: \(fullAddr.isEmpty ? "보호자 자택" : fullAddr)", color: BaldongTheme.accentSlate)
            detailBullet("• 자택 출입: \(form.resolvedEntrySummary)", color: BaldongTheme.accentSky)
            detailBullet("• 목적/과목: \(purposeStr) | \(form.selectedDepartment) (\(symptomStr))", color: BaldongTheme.textBody)
            if !form.customSymptomNote.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                detailBullet("• 특이사항 메모: \(form.customSymptomNote)", color: .gray)
            }
            if form.hasPetInsurance {
                detailBullet("• 🐾 펫보험: \(form.selectedInsuranceCompany) (서류 발급 요청)", color: BaldongTheme.accentGreen, bold: true)
            }
        }
        .padding(14)
        .background(BaldongTheme.softCardBg)
        .cornerRadius(12)
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color(hex: 0xE2E8F0), lineWidth: 1))
    }

    private func detailBullet(_ text: String, color: Color, bold: Bool = false) -> some View {
        Text(text)
            .font(.system(size: 12, weight: bold ? .bold : .regular))
            .foregroundColor(color)
    }
}

private struct BookingStep2PriceCardView: View {
    @EnvironmentObject private var store: BaldongAppStore
    @ObservedObject var form: BookingFormModel

    var body: some View {
        let availableCoupons = store.coupons.filter { !$0.isUsed }
        let activeCoupon = form.validSelectedCoupon(from: store.coupons)
        let bd = form.breakdown(availablePoints: store.profile.points, coupons: store.coupons)
        let maxPts = form.maxUsablePoints(availablePoints: store.profile.points, coupons: store.coupons)

        VStack(alignment: .leading, spacing: 7) {
            Text("💰 최종 결제 금액 산정")
                .font(.system(size: 13.5, weight: .bold))
                .foregroundColor(BaldongTheme.accentAmberDark)
            Divider()

            priceRow("기본 케어 이동 요금", value: BaldongTheme.formatWon(bd.basePrice), color: Color(hex: 0x78350F))

            if bd.multiPetAddOn > 0 {
                priceRow("🐾 다둥이 추가 동행 (\(form.effectivePetCount)마리)", value: "+\(BaldongTheme.formatWon(bd.multiPetAddOn))", color: Color(hex: 0x7C3AED), bold: true)
            }
            if bd.waitingPackagePrice > 0 {
                priceRow("⏱️ 대기시간 안심 패키지 (총 \(form.waitingHours)시간)", value: "+\(BaldongTheme.formatWon(bd.waitingPackagePrice))", color: BaldongTheme.accentSky, bold: true)
            }
            if bd.weightSurcharge > 0 {
                priceRow("⚖️ 반려견 몸무게 추가 (\(BookingPricingEngine.weightRangeLabel(for: form.petWeightKg)))", value: "+\(BaldongTheme.formatWon(bd.weightSurcharge))", color: BaldongTheme.accentAmber, bold: true)
            }
            if let est = form.distanceEstimate {
                if est.surchargeWon > 0 {
                    let excessKm = String(format: "%.1f", max(0.0, est.roundTripKm - 10.0))
                    VStack(alignment: .leading, spacing: 3) {
                        HStack {
                            Text("\(est.isRealNavi ? "🚕" : "📏") 거리 초과 추가금 (카카오내비 왕복 약 \(String(format: "%.1f", est.roundTripKm))km)")
                                .font(.system(size: 12, weight: .heavy))
                                .foregroundColor(Color(hex: 0x92400E))
                            Spacer()
                            Text("+\(BaldongTheme.formatWon(est.surchargeWon))")
                                .font(.system(size: 12.5, weight: .heavy))
                                .foregroundColor(Color(hex: 0xB45309))
                        }
                        Text("기본 10km 무료 · 초과분 \(excessKm)km × 850원 (\(est.isRealNavi ? "카카오내비 추천경로 사전 확정" : "사전 확정") · 추가 거리요금·통행료 0원)")
                            .font(.system(size: 10.5, weight: .semibold))
                            .foregroundColor(Color(hex: 0xB45309))
                    }
                    .padding(.horizontal, 10)
                    .padding(.vertical, 8)
                    .background(Color(hex: 0xFFFBEB))
                    .cornerRadius(9)
                    .overlay(RoundedRectangle(cornerRadius: 9).stroke(Color(hex: 0xF59E0B), lineWidth: 1.2))
                } else {
                    priceRow("📏 예상 이동거리 (왕복 약 \(String(format: "%.1f", est.roundTripKm))km)", value: "무료 (10km 이내)", color: BaldongTheme.accentGreenDark, bold: true)
                }
            }

            // 🎟️ 보유 할인 쿠폰 선택 (Android 1:1)
            if !availableCoupons.isEmpty {
                VStack(alignment: .leading, spacing: 6) {
                    HStack {
                        Text("🎟️ 보유 쿠폰 선택 (\(availableCoupons.count)장 사용 가능)")
                            .font(.system(size: 11.5, weight: .bold))
                            .foregroundColor(Color(hex: 0x047857))
                        Spacer()
                        if activeCoupon != nil && bd.couponDiscount > 0 {
                            Text("-\(BaldongTheme.formatWon(bd.couponDiscount)) 적용")
                                .font(.system(size: 11.5, weight: .heavy))
                                .foregroundColor(Color(hex: 0x059669))
                        }
                    }
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 6) {
                            ForEach(availableCoupons) { coupon in
                                let isSelected = activeCoupon?.id == coupon.id
                                let eligible = bd.grossTotal >= coupon.minOrderAmount
                                Button(action: {
                                    guard eligible else {
                                        store.showToast("⚠️ \(BaldongTheme.formatWon(coupon.minOrderAmount)) 이상 결제 시 사용 가능한 쿠폰입니다.")
                                        return
                                    }
                                    if isSelected {
                                        form.selectedCouponId = nil
                                    } else {
                                        form.selectedCouponId = coupon.id
                                        store.showToast("🎟️ [\(coupon.title)] -\(BaldongTheme.formatWon(coupon.discountAmount)) 적용!")
                                    }
                                }) {
                                    Text(isSelected ? "✓ \(coupon.title)" : "\(coupon.title) (-\(BaldongTheme.formatWon(coupon.discountAmount)))")
                                        .font(.system(size: 11, weight: .bold))
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 6)
                                        .background(isSelected ? Color(hex: 0x059669) : Color.white)
                                        .foregroundColor(isSelected ? .white : (eligible ? Color(hex: 0x047857) : BaldongTheme.textSecondary))
                                        .cornerRadius(14)
                                        .overlay(RoundedRectangle(cornerRadius: 14).stroke(isSelected ? Color(hex: 0x059669) : Color(hex: 0x6EE7B7), lineWidth: 1))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }
            }
            if let sel = activeCoupon, bd.couponDiscount > 0 {
                priceRow("🎟️ 쿠폰 할인 (\(sel.title))", value: "-\(BaldongTheme.formatWon(bd.couponDiscount))", color: Color(hex: 0x059669), bold: true)
            }

            // 💰 보유 포인트 차감 사용 (결제 단계 단일화 — 쿠폰과 함께 한 곳에서 적용)
            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Text("💰 보유 포인트 차감 (\(BaldongTheme.formatNumber(store.profile.points))P 보유)")
                        .font(.system(size: 11.5, weight: .bold))
                        .foregroundColor(BaldongTheme.accentAmberDark)
                    Spacer()
                    if bd.appliedPoints > 0 {
                        Text("-\(BaldongTheme.formatWon(bd.appliedPoints)) 적용")
                            .font(.system(size: 11.5, weight: .heavy))
                            .foregroundColor(BaldongTheme.accentRed)
                    }
                }
                if maxPts > 0 {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 6) {
                            step2PointChip(title: "미사용", amount: 0, appliedPoints: bd.appliedPoints)
                            if store.profile.points >= 1000 && maxPts >= 1000 {
                                step2PointChip(title: "1,000P", amount: 1000, appliedPoints: bd.appliedPoints)
                            }
                            if store.profile.points >= 2000 && maxPts >= 2000 {
                                step2PointChip(title: "2,000P", amount: 2000, appliedPoints: bd.appliedPoints)
                            }
                            if store.profile.points >= 3000 && maxPts >= 3000 {
                                step2PointChip(title: "3,000P", amount: 3000, appliedPoints: bd.appliedPoints)
                            }
                            step2PointChip(title: "전액 사용 (\(BaldongTheme.formatNumber(maxPts))P)", amount: maxPts, appliedPoints: bd.appliedPoints)
                        }
                    }
                    Text("※ 결제 확정 시 사용한 포인트가 즉시 차감되며 포인트 내역에 기록됩니다. (적립 후 1년 뒤 자동 소멸)")
                        .font(.system(size: 10))
                        .foregroundColor(Color(hex: 0xB45309))
                        .lineSpacing(2)
                }
            }

            Divider()

            HStack {
                Text("최종 가결제 승인액")
                    .font(.system(size: 13.5, weight: .bold))
                    .foregroundColor(BaldongTheme.accentAmberDark)
                Spacer()
                HStack(alignment: .lastTextBaseline, spacing: 2) {
                    Text(BaldongTheme.formatNumber(bd.finalPayableAmount))
                        .font(.system(size: 21, weight: .heavy))
                        .foregroundColor(BaldongTheme.accentAmber)
                    Text("원")
                        .font(.system(size: 13.5, weight: .bold))
                        .foregroundColor(Color(hex: 0xB45309))
                }
            }

            Text("🚕 이동 거리: 카카오내비 기준 왕복 총 10km 무료 (초과 1km당 850원 사전 확정 · 운행 중 추가 거리요금·시내 통행료 0원)")
                .font(.system(size: 10))
                .foregroundColor(BaldongTheme.accentAmberDark)
                .lineSpacing(2)
        }
        .padding(14)
        .background(BaldongTheme.softAmberBg)
        .cornerRadius(12)
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.softAmberBorder, lineWidth: 1))
    }

    private func step2PointChip(title: String, amount: Int, appliedPoints: Int) -> some View {
        let sel = appliedPoints == amount
        return Button(action: {
            form.usePointsAmount = amount
            if amount > 0 {
                store.showToast("💰 \(BaldongTheme.formatNumber(amount))P 포인트 차감이 적용되었습니다!")
            }
        }) {
            Text(title)
                .font(.system(size: 11.5, weight: .bold))
                .padding(.horizontal, 10)
                .padding(.vertical, 6)
                .background(sel ? BaldongTheme.accentAmber : Color.white)
                .foregroundColor(sel ? .white : BaldongTheme.accentAmberDark)
                .cornerRadius(14)
                .overlay(RoundedRectangle(cornerRadius: 14).stroke(BaldongTheme.accentAmber, lineWidth: 1))
        }
        .buttonStyle(.plain)
    }

    private func priceRow(_ label: String, value: String, color: Color, bold: Bool = false) -> some View {
        HStack(alignment: .center, spacing: 8) {
            Text(label)
                .font(.system(size: 12, weight: bold ? .bold : .regular))
                .foregroundColor(color)
                .lineLimit(2)
                .fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 4)
            Text(value)
                .font(.system(size: 12, weight: bold ? .bold : .medium))
                .foregroundColor(color)
                .lineLimit(1)
                .fixedSize(horizontal: true, vertical: false)
        }
    }
}

private struct BookingStep2VetFeeNoticeView: View {
    var body: some View {
        HStack(alignment: .top, spacing: 8) {
            Text("💡").font(.system(size: 18))
            VStack(alignment: .leading, spacing: 3) {
                Text("동물병원 진료비 수납 원칙 안내")
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(Color(hex: 0x1E40AF))
                Text("가드 개인 사비 지불 및 회사 대납 결제는 일체 불가합니다. 진료 후 동물병원 데스크에서 보호자님께 직접 전화/문자 결제를 진행하며, 결제 수납 확인 즉시 안전 귀가가 진행됩니다.")
                    .font(.system(size: 10.5))
                    .foregroundColor(Color(hex: 0x1E3A8A))
                    .lineSpacing(2)
            }
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color(hex: 0xEFF6FF))
        .cornerRadius(10)
        .overlay(RoundedRectangle(cornerRadius: 10).stroke(Color(hex: 0xBFDBFE), lineWidth: 1))
    }
}

private struct BookingStep2ConsentAndSignatureView: View {
    @ObservedObject var form: BookingFormModel

    var body: some View {
        let finalHospital = form.selectedHospital?.name ?? "명지24시온누리메디컬센터"

        VStack(alignment: .leading, spacing: 10) {
            Text("📋 병원 대리 수속 위임장 & 보호자 자필 서명")
                .font(.system(size: 13, weight: .bold))
                .foregroundColor(Color(hex: 0x312E81))

            Text("진료비 사전 승인 상한 선택")
                .font(.system(size: 11.5, weight: .bold))
                .foregroundColor(BaldongTheme.textBody)

            ForEach(BookingFormModel.vetLimitOptions, id: \.self) { opt in
                let sel = form.vetFeeApprovalLimit == opt
                Button(action: { form.vetFeeApprovalLimit = opt }) {
                    HStack(spacing: 8) {
                        Image(systemName: sel ? "largecircle.fill.circle" : "circle")
                            .foregroundColor(sel ? Color(hex: 0x4338CA) : .gray)
                        Text(opt)
                            .font(.system(size: 11.5, weight: sel ? .bold : .regular))
                            .foregroundColor(BaldongTheme.textPrimary)
                        Spacer()
                    }
                    .padding(9)
                    .background(sel ? Color(hex: 0xEEF2FF) : Color.white)
                    .cornerRadius(8)
                    .overlay(RoundedRectangle(cornerRadius: 8).stroke(sel ? Color(hex: 0x4338CA) : BaldongTheme.softSlateBorder, lineWidth: 1))
                }
                .buttonStyle(.plain)
            }

            Button(action: { form.proxyConsentAgreed.toggle() }) {
                HStack(alignment: .top, spacing: 8) {
                    Image(systemName: form.proxyConsentAgreed ? "checkmark.square.fill" : "square")
                        .foregroundColor(form.proxyConsentAgreed ? Color(hex: 0x4338CA) : .gray)
                    Text("[필수] 보호자 \(form.ownerName.isEmpty ? "본인" : form.ownerName)은(는) [\(form.petName.isEmpty ? "반려동물" : form.petName)]의 [\(finalHospital)] 접수·진료 동행·처방약 수령을 발자국동행 전담 가드에게 위임함에 동의합니다.")
                        .font(.system(size: 11.5, weight: .semibold))
                        .foregroundColor(BaldongTheme.textPrimary)
                        .multilineTextAlignment(.leading)
                }
            }
            .buttonStyle(.plain)

            // 자필 전자서명 패드
            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Text("✍️ 보호자 자필 전자서명 (손가락으로 서명해 주세요)")
                        .font(.system(size: 11.5, weight: .bold))
                        .foregroundColor(BaldongTheme.textBody)
                    Spacer()
                    Button(action: { form.signatureStrokes.removeAll() }) {
                        Text("지우기")
                            .font(.system(size: 11, weight: .bold))
                            .foregroundColor(BaldongTheme.accentRed)
                    }
                }

                ZStack {
                    RoundedRectangle(cornerRadius: 10)
                        .fill(Color.white)
                    if !form.hasSignature {
                        Text("여기에 보호자 성함을 서명해 주세요")
                            .font(.system(size: 12))
                            .foregroundColor(Color(hex: 0x94A3B8))
                    }
                    SignaturePadCanvas(strokes: $form.signatureStrokes)
                }
                .frame(height: 110)
                .overlay(RoundedRectangle(cornerRadius: 10).stroke(form.hasSignature ? Color(hex: 0x4338CA) : BaldongTheme.softSlateBorder, lineWidth: 1.2))
            }
        }
        .padding(14)
        .background(Color(hex: 0xF8FAFC))
        .cornerRadius(12)
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color(hex: 0xC7D2FE), lineWidth: 1.2))
    }
}

private struct BookingStep2PaymentMethodView: View {
    @ObservedObject var form: BookingFormModel

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 6) {
                Text("⚡").font(.system(size: 15))
                Text("결제 수단 선택")
                    .font(.system(size: 13.5, weight: .bold))
                    .foregroundColor(BaldongTheme.textPrimary)
            }

            HStack(spacing: 6) {
                paymentBrandButton(id: "네이버페이", label: "N pay", activeBg: Color(hex: 0x03C75A), activeFg: .white)
                paymentBrandButton(id: "카카오페이", label: "카카오페이", activeBg: Color(hex: 0xFFEB00), activeFg: Color(hex: 0x381E1F))
                paymentBrandButton(id: "토스페이", label: "toss pay", activeBg: Color(hex: 0x0064FF), activeFg: .white)
                paymentBrandButton(id: "신용/체크카드", label: "일반카드", activeBg: BaldongTheme.textPrimary, activeFg: .white)
            }

            Text(form.paymentDescriptionText)
                .font(.system(size: 11))
                .foregroundColor(BaldongTheme.textSecondary)
        }
        .padding(14)
        .background(Color.white)
        .cornerRadius(12)
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color(hex: 0xE2E8F0), lineWidth: 1))
    }

    private func paymentBrandButton(id: String, label: String, activeBg: Color, activeFg: Color) -> some View {
        let sel = form.selectedPaymentMethod == id
        return Button(action: { form.selectedPaymentMethod = id }) {
            Text(label)
                .font(.system(size: 12, weight: .bold))
                .frame(maxWidth: .infinity)
                .padding(.vertical, 11)
                .background(sel ? activeBg : BaldongTheme.softSlateBg)
                .foregroundColor(sel ? activeFg : BaldongTheme.accentSlate)
                .cornerRadius(8)
        }
        .buttonStyle(.plain)
    }
}

private struct BookingStep2SafePaymentNoticeView: View {
    var body: some View {
        VStack(alignment: .leading, spacing: 5) {
            HStack(spacing: 5) {
                Text("🛡️").font(.system(size: 14))
                Text("안심 사전 가결제 & 무료 취소 보장 안내")
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(Color(hex: 0x166534))
            }
            Text("• 사전 가결제(한도 가승인)는 진료 완료 후 실제 케어 시간에 따라 최종 정산(차액 환불/추가 청구)됩니다.")
                .font(.system(size: 11))
                .foregroundColor(Color(hex: 0x14532D))
                .lineSpacing(2)
            Text("• 💡 관리자(가드)가 배차를 승낙하기 전까지 [예약 내역]에서 본인이 직접 언제든지 100% 무료 취소/삭제 및 가결제 승인 자동 취소가 가능합니다.")
                .font(.system(size: 11, weight: .bold))
                .foregroundColor(Color(hex: 0x166534))
                .lineSpacing(2)
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(BaldongTheme.softGreenBg)
        .cornerRadius(10)
        .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softGreenBorder, lineWidth: 1))
    }
}

// MARK: - 하단 고정 실시간 요금 & 3단계 액션 바 (Android 3-Step Sticky Bar 1:1)
private struct BookingBottomActionBarView: View {
    @EnvironmentObject private var store: BaldongAppStore
    @ObservedObject var form: BookingFormModel
    let onDismiss: () -> Void
    let onGoToStep2: () -> Void
    let onGoToStep3: () -> Void
    let onOpenPayment: () -> Void

    var body: some View {
        let bd = form.breakdown(availablePoints: store.profile.points, coupons: store.coupons)
        let hintText = form.livePriceHintText(availablePoints: store.profile.points, coupons: store.coupons)
        let hasDistanceExtra = bd.distanceSurcharge > 0

        VStack(spacing: 8) {
            // 실시간 합계 요약 스트립
            HStack(alignment: .firstTextBaseline, spacing: 6) {
                Text(hintText)
                    .font(.system(size: 10.5, weight: .semibold))
                    .foregroundColor(hasDistanceExtra ? Color(hex: 0xC2410C) : BaldongTheme.textSecondary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
                Spacer(minLength: 4)
                HStack(alignment: .lastTextBaseline, spacing: 2) {
                    Text(BaldongTheme.formatNumber(bd.finalPayableAmount))
                        .font(.system(size: 18, weight: .heavy))
                        .foregroundColor(hasDistanceExtra ? Color(hex: 0xEA580C) : BaldongTheme.textPrimary)
                    Text("원")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(BaldongTheme.textBody)
                }
            }

            HStack(spacing: 10) {
                if form.bookingStep == 1 {
                    Button(action: onDismiss) {
                        Text("취소")
                            .font(.system(size: 13.5, weight: .semibold))
                            .foregroundColor(BaldongTheme.textSecondary)
                            .padding(.horizontal, 16)
                            .frame(height: 46)
                            .background(BaldongTheme.softSlateBg)
                            .cornerRadius(12)
                    }
                    .buttonStyle(.plain)

                    Button(action: onGoToStep2) {
                        Text("다음: 출입·옵션 ➔")
                            .font(.system(size: 14, weight: .heavy))
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .frame(height: 46)
                            .background(BaldongTheme.accentSky)
                            .cornerRadius(12)
                    }
                    .buttonStyle(.plain)
                } else if form.bookingStep == 2 {
                    Button(action: { withAnimation { form.bookingStep = 1 } }) {
                        Text("← 이전")
                            .font(.system(size: 13.5, weight: .bold))
                            .foregroundColor(BaldongTheme.textBody)
                            .padding(.horizontal, 16)
                            .frame(height: 46)
                            .background(Color.white)
                            .cornerRadius(12)
                            .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))
                    }
                    .buttonStyle(.plain)

                    Button(action: onGoToStep3) {
                        Text("다음: 서명·결제 ➔")
                            .font(.system(size: 14, weight: .heavy))
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .frame(height: 46)
                            .background(BaldongTheme.accentSky)
                            .cornerRadius(12)
                    }
                    .buttonStyle(.plain)
                } else {
                    Button(action: { withAnimation { form.bookingStep = 2 } }) {
                        Text("← 이전")
                            .font(.system(size: 13.5, weight: .bold))
                            .foregroundColor(BaldongTheme.textBody)
                            .padding(.horizontal, 16)
                            .frame(height: 46)
                            .background(Color.white)
                            .cornerRadius(12)
                            .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))
                    }
                    .buttonStyle(.plain)

                    let activeProvider = PaymentGatewayProvider.fromSelectedMethod(form.selectedPaymentMethod)
                    let isActiveSandbox = TossPaymentsConfig.isProviderSandbox(activeProvider)
                    let isFullPointPay = bd.finalPayableAmount <= 0
                    let payBtnTitle = isFullPointPay
                        ? "💰 포인트 전액 결제 (0원) 예약 확정"
                        : (isActiveSandbox
                            ? "\(activeProvider.icon) 결제하고 예약 접수 (\(BaldongTheme.formatWon(bd.finalPayableAmount)))"
                            : "\(activeProvider.icon) \(BaldongTheme.formatWon(bd.finalPayableAmount)) 결제하고 예약 접수")

                    Button(action: onOpenPayment) {
                        Text(payBtnTitle)
                            .font(.system(size: 13, weight: .heavy))
                            .foregroundColor(isFullPointPay ? .white : activeProvider.onBrandColor)
                            .lineLimit(1)
                            .minimumScaleFactor(0.76)
                            .frame(maxWidth: .infinity)
                            .frame(height: 46)
                            .background(isFullPointPay ? BaldongTheme.accentTeal : activeProvider.brandColor)
                            .cornerRadius(12)
                    }
                    .buttonStyle(.plain)
                    .disabled(form.isFinalizingOrder)
                }
            }
        }
        .padding(.horizontal, 14)
        .padding(.top, 9)
        .padding(.bottom, 10)
        .background(Color.white)
        .overlay(Divider(), alignment: .top)
    }
}

// MARK: - 시간 슬롯 선택 시트
private struct BookingTimeSlotPickerSheet: View {
    let title: String
    let subtitle: String
    var availableSlots: [String] = BookingFormModel.timeSlots
    var maxExclusiveSlot: String? = nil
    @Binding var selected: String
    @Binding var isPresented: Bool
    var onSelect: ((String) -> Void)? = nil

    var body: some View {
        let maxIdx: Int? = maxExclusiveSlot.flatMap { BookingFormModel.timeSlots.firstIndex(of: $0) }
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    if maxExclusiveSlot != nil {
                        Text(subtitle)
                            .font(.system(size: 12, weight: .bold))
                            .foregroundColor(BaldongTheme.accentSkyDark)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(BaldongTheme.softSkyBg)
                            .cornerRadius(8)
                            .overlay(RoundedRectangle(cornerRadius: 8).stroke(BaldongTheme.softSkyBorder, lineWidth: 1))
                    } else {
                        Text(subtitle)
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)
                    }

                    LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible()), GridItem(.flexible())], spacing: 8) {
                        ForEach(availableSlots, id: \.self) { slot in
                            let sel = selected == slot
                            let slotIdx = BookingFormModel.timeSlots.firstIndex(of: slot) ?? -1
                            let isAllowed = (maxIdx == nil) || (slotIdx >= 0 && slotIdx < (maxIdx ?? Int.max))
                            Button(action: {
                                guard isAllowed else { return }
                                selected = slot
                                onSelect?(slot)
                                isPresented = false
                            }) {
                                Text(slot)
                                    .font(.system(size: 12.5, weight: .bold))
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 12)
                                    .background(
                                        !isAllowed
                                            ? Color(hex: 0xF1F5F9)
                                            : (sel ? BaldongTheme.accentSky : Color.white)
                                    )
                                    .foregroundColor(
                                        !isAllowed
                                            ? Color(hex: 0x94A3B8)
                                            : (sel ? .white : BaldongTheme.textPrimary)
                                    )
                                    .cornerRadius(10)
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 10).stroke(
                                            !isAllowed
                                                ? Color(hex: 0xE2E8F0)
                                                : (sel ? BaldongTheme.accentSkyDark : BaldongTheme.warmBrown),
                                            lineWidth: 1
                                        )
                                    )
                            }
                            .disabled(!isAllowed)
                            .buttonStyle(.plain)
                        }
                    }
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { isPresented = false }
                }
            }
        }
    }
}

// MARK: - 보호자 자필 전자서명 캔버스 (iOS 16+ 호환)
private struct SignaturePadCanvas: View {
    @Binding var strokes: [[CGPoint]]
    @State private var currentStroke: [CGPoint] = []

    var body: some View {
        Canvas { context, _ in
            for stroke in strokes {
                var path = Path()
                if let first = stroke.first {
                    path.move(to: first)
                    for pt in stroke.dropFirst() {
                        path.addLine(to: pt)
                    }
                }
                context.stroke(path, with: .color(BaldongTheme.textPrimary), style: StrokeStyle(lineWidth: 2.5, lineCap: .round, lineJoin: .round))
            }
            if !currentStroke.isEmpty {
                var path = Path()
                path.move(to: currentStroke[0])
                for pt in currentStroke.dropFirst() {
                    path.addLine(to: pt)
                }
                context.stroke(path, with: .color(BaldongTheme.accentSkyDark), style: StrokeStyle(lineWidth: 2.5, lineCap: .round, lineJoin: .round))
            }
        }
        .contentShape(Rectangle())
        .highPriorityGesture(
            DragGesture(minimumDistance: 0)
                .onChanged { value in
                    currentStroke.append(value.location)
                }
                .onEnded { _ in
                    if currentStroke.count >= 2 {
                        strokes.append(currentStroke)
                    }
                    currentStroke = []
                }
        )
    }
}

// MARK: - 도어락 출입 보안 유의사항·면책 고지 및 고객 자필 전자 서명 시트
private struct DoorlockSecurityAgreementSheet: View {
    @ObservedObject var form: BookingFormModel
    @Environment(\.dismiss) private var dismiss

    @State private var agreed: Bool = false
    @State private var draftStrokes: [[CGPoint]] = []
    @State private var padSize: CGSize = CGSize(width: 320, height: 130)

    private var hasDraftSignature: Bool {
        draftStrokes.contains { $0.count >= 2 }
    }

    private var canConfirm: Bool {
        agreed && hasDraftSignature
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                // 상단 보안 경고 헤더
                VStack(alignment: .leading, spacing: 4) {
                    Text("🔐 도어락 출입 보안 유의사항 및 면책 동의")
                        .font(.system(size: 15.5, weight: .heavy))
                        .foregroundColor(.white)
                    Text("배차 종료 즉시 자택 도어락 비밀번호 변경 필수 안내")
                        .font(.system(size: 11.5, weight: .medium))
                        .foregroundColor(Color(red: 1.0, green: 0.79, blue: 0.79))
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, 18)
                .padding(.vertical, 15)
                .background(Color(red: 0.60, green: 0.11, blue: 0.11))

                ScrollView {
                    VStack(alignment: .leading, spacing: 14) {
                        // 핵심 경고 안내 카드
                        VStack(alignment: .leading, spacing: 9) {
                            Text("⚠️ 도어락 비밀번호 이용 전 반드시 확인해 주세요")
                                .font(.system(size: 12.5, weight: .heavy))
                                .foregroundColor(Color(red: 0.60, green: 0.11, blue: 0.11))

                            Text("1. 배차 종료 즉시 비밀번호 변경 의무\n동행 배차가 종료되는 즉시, 고객님께서는 반드시 자택 도어락 비밀번호를 변경(또는 일회용 임시 비밀번호 삭제)해 주셔야 합니다.")
                                .font(.system(size: 11.5))
                                .foregroundColor(Color(red: 0.50, green: 0.11, blue: 0.11))
                                .lineSpacing(3)

                            Text("2. 암호화 1회 열람 및 자동 영구 파기\n입력하신 공동현관 및 자택 도어락 비밀번호는 암호화되어 배정된 담당 가드에게만 픽업 시 1회성으로 열람되며, 배차 완료 즉시 서버에서 영구 파기됩니다.")
                                .font(.system(size: 11.5))
                                .foregroundColor(Color(red: 0.50, green: 0.11, blue: 0.11))
                                .lineSpacing(3)

                            Text("3. 비밀번호 미변경 시 회사 면책 안내\n배차(동행 서비스)가 종료된 이후 도어락 비밀번호를 변경하지 않아 추후 발생하는 보안 사고 및 일체의 문제·손해에 대하여 당사(발자국동행)는 민·형사상 책임을 지지 않습니다.")
                                .font(.system(size: 11.5, weight: .bold))
                                .foregroundColor(Color(red: 0.72, green: 0.11, blue: 0.11))
                                .lineSpacing(3)
                                .padding(10)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .background(Color.white)
                                .cornerRadius(8)
                                .overlay(RoundedRectangle(cornerRadius: 8).stroke(Color(red: 0.99, green: 0.79, blue: 0.79), lineWidth: 1))
                        }
                        .padding(13)
                        .background(BaldongTheme.softRedBg)
                        .cornerRadius(12)
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.softRedBorder, lineWidth: 1.2))

                        // 필수 동의 체크박스
                        Button(action: { agreed.toggle() }) {
                            HStack(alignment: .top, spacing: 10) {
                                Image(systemName: agreed ? "checkmark.square.fill" : "square")
                                    .font(.system(size: 20))
                                    .foregroundColor(agreed ? BaldongTheme.accentGreenDark : BaldongTheme.textSecondary)
                                Text("배차 종료 즉시 도어락 비밀번호를 변경할 것과, 미변경 시 발생하는 추후 문제에 대해 회사(발자국동행)가 책임지지 않음을 확인하고 동의합니다. (필수)")
                                    .font(.system(size: 11.5, weight: .bold))
                                    .foregroundColor(agreed ? BaldongTheme.accentGreenDark : BaldongTheme.textPrimary)
                                    .multilineTextAlignment(.leading)
                                    .lineSpacing(3)
                            }
                            .padding(12)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(agreed ? BaldongTheme.softGreenBg : BaldongTheme.softCardBg)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(agreed ? BaldongTheme.accentGreen : BaldongTheme.softSlateBorder, lineWidth: 1.2))
                        }
                        .buttonStyle(.plain)

                        // 고객 자필 전자 서명란
                        VStack(alignment: .leading, spacing: 6) {
                            HStack {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("✍️ 고객 자필 전자 서명 (필수)")
                                        .font(.system(size: 12.5, weight: .heavy))
                                        .foregroundColor(BaldongTheme.textPrimary)
                                    Text("서명자: \(form.ownerName.trimmingCharacters(in: .whitespaces).isEmpty ? "보호자 고객" : form.ownerName) · 동의 일시 자동 기록")
                                        .font(.system(size: 10.5))
                                        .foregroundColor(BaldongTheme.textSecondary)
                                }
                                Spacer()
                                Button(action: { draftStrokes = [] }) {
                                    Text("지우기")
                                        .font(.system(size: 11.5, weight: .bold))
                                        .foregroundColor(BaldongTheme.accentRed)
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 5)
                                        .background(BaldongTheme.softRedBg)
                                        .cornerRadius(8)
                                }
                                .buttonStyle(.plain)
                            }

                            ZStack {
                                RoundedRectangle(cornerRadius: 12)
                                    .fill(Color.white)
                                if !hasDraftSignature {
                                    Text("여기에 손가락으로 고객 성함을 서명해 주세요")
                                        .font(.system(size: 12))
                                        .foregroundColor(BaldongTheme.textSecondary)
                                }
                                GeometryReader { geo in
                                    SignaturePadCanvas(strokes: $draftStrokes)
                                        .onAppear { padSize = geo.size }
                                        .onChange(of: geo.size) { newSize in padSize = newSize }
                                }
                            }
                            .frame(height: 135)
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                            .overlay(
                                RoundedRectangle(cornerRadius: 12)
                                    .stroke(hasDraftSignature ? BaldongTheme.accentGreen : BaldongTheme.softSlateBorder, lineWidth: 1.5)
                            )
                        }
                    }
                    .padding(16)
                }

                // 하단 버튼 영역
                HStack(spacing: 10) {
                    Button(action: { dismiss() }) {
                        Text("취소")
                            .font(.system(size: 13.5, weight: .bold))
                            .foregroundColor(BaldongTheme.textBody)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 13)
                            .background(Color.white)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))
                    }
                    .buttonStyle(.plain)

                    Button(action: {
                        let renderedUrl = Self.renderStrokesToDataUrl(draftStrokes, canvasSize: padSize)
                        form.doorlockLiabilityAgreed = true
                        form.doorlockSignatureStrokes = draftStrokes
                        form.doorlockSignatureDataUrl = renderedUrl
                        form.doorlockSignedAt = Int64(Date().timeIntervalSince1970 * 1000)
                        form.homeEntryType = "🔑 도어락 비밀번호"
                        dismiss()
                    }) {
                        Text("동의 및 서명 완료")
                            .font(.system(size: 13.5, weight: .heavy))
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 13)
                            .background(canConfirm ? Color(red: 0.72, green: 0.11, blue: 0.11) : BaldongTheme.softSlateBorder)
                            .cornerRadius(10)
                    }
                    .buttonStyle(.plain)
                    .disabled(!canConfirm)
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 12)
                .background(BaldongTheme.softCardBg)
                .overlay(Divider(), alignment: .top)
            }
            .navigationBarHidden(true)
            .onAppear {
                agreed = form.doorlockLiabilityAgreed
                draftStrokes = form.doorlockSignatureStrokes
            }
        }
    }

    private static func renderStrokesToDataUrl(_ strokes: [[CGPoint]], canvasSize: CGSize) -> String {
        guard !strokes.isEmpty, canvasSize.width > 1, canvasSize.height > 1 else { return "" }
        let targetSize = CGSize(width: 420, height: 160)
        let sx = targetSize.width / canvasSize.width
        let sy = targetSize.height / canvasSize.height

        let renderer = UIGraphicsImageRenderer(size: targetSize)
        let image = renderer.image { ctx in
            UIColor.white.setFill()
            ctx.fill(CGRect(origin: .zero, size: targetSize))

            let cg = ctx.cgContext
            cg.setStrokeColor(UIColor(red: 0.06, green: 0.09, blue: 0.16, alpha: 1.0).cgColor)
            cg.setLineWidth(4.5)
            cg.setLineCap(.round)
            cg.setLineJoin(.round)

            for stroke in strokes where stroke.count >= 2 {
                cg.beginPath()
                cg.move(to: CGPoint(x: stroke[0].x * sx, y: stroke[0].y * sy))
                for pt in stroke.dropFirst() {
                    cg.addLine(to: CGPoint(x: pt.x * sx, y: pt.y * sy))
                }
                cg.strokePath()
            }
        }
        guard let pngData = image.pngData() else { return "" }
        return "data:image/png;base64,\(pngData.base64EncodedString())"
    }
}

