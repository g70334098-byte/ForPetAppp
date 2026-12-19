import Foundation

// MARK: - 186개 부산·양산 제휴/등록 동물병원 모델
struct HospitalInfo: Identifiable, Codable, Hashable {
    let id: String
    let name: String
    let region: String
    let type: String
    let address: String
    let phone: String
    let targetSpecies: [String]
    let departments: [String]
    let additionalServices: [String]
    let businessHours: String
    let parkingInfo: String
    let lat: Double
    let lng: Double

    var is24Hour: Bool {
        type.contains("24시") || name.contains("24시") || businessHours.contains("24시간")
    }

    var telURL: URL? {
        let firstPhone = phone.components(separatedBy: "/").first ?? phone
        let digits = firstPhone.filter { $0.isNumber }
        guard digits.count >= 8 else { return nil }
        return URL(string: "tel://\(digits)")
    }
}

// MARK: - 동행 서비스 3가지 트림 (Android 100% 동일)
enum ServiceTrim: String, CaseIterable, Identifiable {
    case reserved = "📅 예약 진료 (예약 O)"
    case walkIn = "🚗 당일 미예약 (예약 X)"
    case emergency = "🚨 긴급 출동 (최우선)"

    var id: String { rawValue }

    var shortTitle: String {
        switch self {
        case .reserved: return "예약 진료"
        case .walkIn: return "당일 미예약"
        case .emergency: return "긴급 출동"
        }
    }

    var subtitle: String {
        switch self {
        case .reserved: return "병원 사전 예약 완료 시 · 기본 동행"
        case .walkIn: return "현장 접수·대기 포함 당일 동행"
        case .emergency: return "운영시간(09~19시) 내 최우선 긴급 배차"
        }
    }

    var basePrice: Int {
        switch self {
        case .reserved: return 33_000
        case .walkIn: return 38_500
        case .emergency: return 55_000
        }
    }
}

// MARK: - 다중 가드 1·2·3호차 슬롯 (Android & gate96 100% 동일)
enum GuardSlot: String, CaseIterable, Identifiable {
    case guard1 = "guard1"
    case guard2 = "guard2"
    case guard3 = "guard3"

    var id: String { rawValue }

    var label: String {
        switch self {
        case .guard1: return "1호차 (메인 케어카)"
        case .guard2: return "2호차 (서브 케어카)"
        case .guard3: return "3호차 (지원 케어카)"
        }
    }

    var defaultGuardName: String {
        switch self {
        case .guard1: return "박찬헌 가드"
        case .guard2: return "2호차 전담 가드"
        case .guard3: return "3호차 전담 가드"
        }
    }

    var defaultCarPlate: String {
        switch self {
        case .guard1: return "발동 케어카 1호 (부산 38가 5394)"
        case .guard2: return "발동 케어카 2호 (부산)"
        case .guard3: return "발동 케어카 3호 (부산)"
        }
    }
}

// MARK: - 예약 오더 모델 (Firestore orders 컬렉션 1:1 호환)
struct BookingItem: Identifiable, Codable, Hashable {
    var id: String
    var userId: String = ""
    var userEmail: String = ""
    var serviceTrim: String = ServiceTrim.reserved.rawValue
    var serviceType: String = "병원 진료 동행"
    var species: String = "🐶 강아지"
    var petName: String
    var ownerName: String
    var ownerPhone: String
    var pickupAddress: String
    var hospitalName: String
    var time: String
    var status: String = "1. 배차 대기 중"
    var dispatchStatus: String = "배차 대기"
    var assignedGuardName: String = ""
    var vehicleInfo: String = "발동 케어카 (펫전용차)"
    var symptomNote: String = ""
    var estimatedPrice: String = "33,000원 (가결제)"
    var waitingPackageHours: Int = 0
    var isCompleted: Bool = false
    var trackingToken: String = ""
    var createdAt: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
    var updatedAt: Int64 = Int64(Date().timeIntervalSince1970 * 1000)

    var resolvedTrackingToken: String {
        if trackingToken.count >= 12 { return trackingToken }
        let clean = id.filter { $0.isLetter || $0.isNumber }
        return "TRK_\(clean.isEmpty ? String(createdAt) : clean)_BALDONG"
    }

    var familyTrackingURLString: String {
        "https://baldong.com/track.html?t=\(resolvedTrackingToken)"
    }

    var isCancelled: Bool {
        let up = dispatchStatus.uppercased()
        return up == "CANCELLED" || up == "REFUNDED" || status.contains("취소") || status.contains("환불")
    }

    static func generateOrderId() -> String {
        let f = DateFormatter()
        f.dateFormat = "yyyyMMddHHmmss"
        f.locale = Locale(identifier: "ko_KR")
        let suffix = UUID().uuidString.replacingOccurrences(of: "-", with: "").prefix(4).uppercased()
        return "\(f.string(from: Date()))-\(suffix)"
    }
}

// MARK: - 1:1 안심톡 채팅 메시지 (orders/{orderId}/chats 1:1 호환)
struct ChatMessage: Identifiable, Codable, Hashable {
    var id: String = String(Int64(Date().timeIntervalSince1970 * 1000))
    var senderName: String
    var isDriver: Bool
    var messageText: String
    var timestamp: String
    var createdAt: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
    var photoUri: String = ""
}

// MARK: - 보호자 & 반려동물 로컬 프로필
struct GuardianProfile: Codable {
    var ownerName: String = ""
    var ownerPhone: String = ""
    var pickupAddress: String = "부산광역시 "
    var petName: String = ""
    var species: String = "🐶 강아지"
    var petWeightKg: Double = 4.5
    var userEmail: String = ""
}

// MARK: - 요금 계산 엔진 (Android BookingPricingEngine.kt 100% 동일)
struct PriceBreakdown {
    let basePrice: Int
    let multiPetAddOn: Int
    let waitingPackagePrice: Int
    let weightSurcharge: Int
    let finalPayableAmount: Int
}

enum BookingPricingEngine {
    static func weightSurcharge(for weightKg: Double) -> Int {
        switch weightKg {
        case ...5.0: return 0
        case ...8.0: return 3_000
        case ...12.0: return 5_000
        default: return 10_000
        }
    }

    static func weightSurchargeLabel(for weightKg: Double) -> String {
        switch weightKg {
        case ...5.0: return "5.0kg 이하 (+0원)"
        case ...8.0: return "5.1~8.0kg (+3,000원)"
        case ...12.0: return "8.1~12.0kg (+5,000원)"
        default: return "12.1kg 이상 (+10,000원)"
        }
    }

    static func calculate(
        trim: ServiceTrim,
        petCount: Int,
        waitingPackageHours: Int,
        petWeightKg: Double
    ) -> PriceBreakdown {
        let base = trim.basePrice
        let extraPets = max(0, petCount - 1)
        let perExtra = (trim == .emergency) ? 25_000 : 15_000
        let multiPet = extraPets * perExtra
        let waiting: Int
        switch waitingPackageHours {
        case 2: waiting = 28_000
        case 3: waiting = 40_000
        default: waiting = 0
        }
        let weight = weightSurcharge(for: petWeightKg)
        return PriceBreakdown(
            basePrice: base,
            multiPetAddOn: multiPet,
            waitingPackagePrice: waiting,
            weightSurcharge: weight,
            finalPayableAmount: base + multiPet + waiting + weight
        )
    }

    static func isFreeCancellationAllowed(order: BookingItem) -> Bool {
        if order.isCompleted || order.isCancelled { return false }
        let up = order.dispatchStatus.uppercased()
        if up == "ACCEPTED" || up == "CANCELLED" || order.dispatchStatus.contains("수락") || order.dispatchStatus.contains("취소") {
            return false
        }
        let started = ["출발", "픽업", "도착", "진료", "이동", "귀가", "수락", "배차 확정"]
        if started.contains(where: { order.status.contains($0) }) { return false }
        return order.status.contains("대기") || order.status.contains("접수") || order.status == "예약 확정 (배차 완료)"
    }
}

// MARK: - 번들 186개 병원 로더
enum HospitalRepository {
    static func loadBundledHospitals() -> [HospitalInfo] {
        guard let url = Bundle.main.url(forResource: "hospitals_busan", withExtension: "json"),
              let data = try? Data(contentsOf: url),
              let decoded = try? JSONDecoder().decode([HospitalInfo].self, from: data) else {
            return []
        }
        return decoded
    }
}
