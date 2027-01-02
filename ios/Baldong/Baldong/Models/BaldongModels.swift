import Foundation
import CryptoKit
import CommonCrypto

// MARK: - 🔑 AES-256-CBC 도어락 비밀번호 암호화/복호화 헬퍼 (Android DoorlockSecurityManager · Cloud Functions 100% 호환)
enum DoorlockSecurityHelper {
    private static let prefix = "ENC_AES256:"
    private static let keyMask: UInt8 = 0x5A
    private static let maskedKeyBytes: [UInt8] = [
        0x1C, 0x35, 0x28, 0x0A, 0x3F, 0x2E, 0x18, 0x3B,
        0x36, 0x3E, 0x35, 0x34, 0x3D, 0x68, 0x6A, 0x68,
        0x6C, 0x09, 0x3F, 0x39, 0x2F, 0x28, 0x3F, 0x11,
        0x3F, 0x23, 0x68, 0x6F, 0x6C, 0x18, 0x33, 0x2E
    ]

    private static var keyData: Data {
        Data(maskedKeyBytes.map { $0 ^ keyMask })
    }

    static func encrypt(_ plainText: String) -> String {
        let trimmed = plainText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, let plainData = trimmed.data(using: .utf8) else { return "" }

        var ivBytes = [UInt8](repeating: 0, count: kCCBlockSizeAES128)
        let rndStatus = SecRandomCopyBytes(kSecRandomDefault, ivBytes.count, &ivBytes)
        guard rndStatus == errSecSuccess else { return "" }

        let key = keyData
        var outBytes = [UInt8](repeating: 0, count: plainData.count + kCCBlockSizeAES128)
        var outLen: size_t = 0

        let status = key.withUnsafeBytes { keyPtr in
            plainData.withUnsafeBytes { dataPtr in
                CCCrypt(
                    CCOperation(kCCEncrypt),
                    CCAlgorithm(kCCAlgorithmAES),
                    CCOptions(kCCOptionPKCS7Padding),
                    keyPtr.baseAddress,
                    key.count,
                    ivBytes,
                    dataPtr.baseAddress,
                    plainData.count,
                    &outBytes,
                    outBytes.count,
                    &outLen
                )
            }
        }
        guard status == kCCSuccess else { return "" }
        var combined = Data(ivBytes)
        combined.append(contentsOf: outBytes.prefix(outLen))
        return prefix + combined.base64EncodedString()
    }

    static func decrypt(_ cipherText: String) -> String {
        let trimmed = cipherText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return "" }
        guard trimmed.hasPrefix(prefix) else { return trimmed }
        let b64 = String(trimmed.dropFirst(prefix.count))
        guard let combined = Data(base64Encoded: b64), combined.count > kCCBlockSizeAES128 else { return "" }

        let iv = combined.prefix(kCCBlockSizeAES128)
        let enc = combined.dropFirst(kCCBlockSizeAES128)
        let key = keyData
        var outBytes = [UInt8](repeating: 0, count: enc.count + kCCBlockSizeAES128)
        var outLen: size_t = 0

        let status = key.withUnsafeBytes { keyPtr in
            iv.withUnsafeBytes { ivPtr in
                enc.withUnsafeBytes { encPtr in
                    CCCrypt(
                        CCOperation(kCCDecrypt),
                        CCAlgorithm(kCCAlgorithmAES),
                        CCOptions(kCCOptionPKCS7Padding),
                        keyPtr.baseAddress,
                        key.count,
                        ivPtr.baseAddress,
                        encPtr.baseAddress,
                        enc.count,
                        &outBytes,
                        outBytes.count,
                        &outLen
                    )
                }
            }
        }
        guard status == kCCSuccess else { return "" }
        return String(data: Data(outBytes.prefix(outLen)), encoding: .utf8) ?? ""
    }
}

// MARK: - 화면 상태 머신 (Android ScreenState 100% 동일)
enum ScreenState: String {
    case onboarding
    case terms
    case login
    case signUp
    case main
    case driver
    case admin
}

// MARK: - 메인 하단 4개 탭 (Android BaldongMainScreen 100% 동일: 홈 / 이용내역 / 내 반려동물 / 마이페이지)
enum MainTab: Int, Hashable, CaseIterable {
    case home = 0
    case orders = 1
    case myPet = 2
    case myPage = 3

    var emoji: String {
        switch self {
        case .home: return "🏠"
        case .orders: return "📅"
        case .myPet: return "🐾"
        case .myPage: return "👤"
        }
    }

    var sfSymbol: String {
        switch self {
        case .home: return "house.fill"
        case .orders: return "list.bullet.rectangle.portrait.fill"
        case .myPet: return "pawprint.fill"
        case .myPage: return "person.fill"
        }
    }

    var title: String {
        switch self {
        case .home: return "홈"
        case .orders: return "이용내역"
        case .myPet: return "내 반려동물"
        case .myPage: return "마이페이지"
        }
    }

    var headerTitle: String {
        switch self {
        case .home: return "발자국동행"
        case .orders: return "이용내역"
        case .myPet: return "내 반려동물"
        case .myPage: return "마이페이지"
        }
    }
}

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
enum ServiceTrim: String, CaseIterable, Identifiable, Codable {
    case reserved = "📅 예약 진료 (예약 O)"
    case walkIn = "🚗 당일 이동 (미예약)"
    case emergency = "🚨 긴급 출동 (응급)"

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
        case .reserved: return "사전 지정 일시 1:1 수석가드 안심 케어"
        case .walkIn: return "당일 즉시 픽업 & 현장 수속 접수 동행"
        case .emergency: return "09:00~19:00 운영 | 응급실 연계 최우선 배차"
        }
    }

    var basePrice: Int {
        switch self {
        case .reserved: return 35_000
        case .walkIn: return 42_000
        case .emergency: return 59_000
        }
    }

    static func from(raw: String) -> ServiceTrim {
        if raw.contains("긴급") { return .emergency }
        if raw.contains("미예약") || raw.contains("당일") { return .walkIn }
        return .reserved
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
        case .guard2: return "김민수 가드"
        case .guard3: return "이지은 가드"
        }
    }

    var defaultCarPlate: String {
        switch self {
        case .guard1: return "발동 케어카 1호 (부산 38가 5394)"
        case .guard2: return "발동 케어카 2호 (부산 42나 7721)"
        case .guard3: return "발동 케어카 3호 (부산 60수 8888)"
        }
    }
}

// MARK: - 다중 반려동물 프로필 (Android PetProfile 100% 동일)
struct PetProfile: Identifiable, Hashable {
    var id: String = UUID().uuidString
    var species: String = "강아지" // "강아지" | "고양이"
    var name: String = ""
    var ownerRealName: String = ""
    var type: String = ""
    var gender: String = "남아"
    var neutered: Bool = true
    var isRegistered: Bool = false
    var weight: String = ""
    var hospital: String = ""
    var symptoms: String = ""
    var birthMillis: Int64? = nil
    var petTags: String = ""
    var photoDataUri: String = ""

    var emoji: String {
        species.contains("고양이") ? "🐱" : "🐶"
    }

    var weightDouble: Double {
        let cleaned = weight.replacingOccurrences(of: "kg", with: "").trimmingCharacters(in: .whitespacesAndNewlines)
        return Double(cleaned) ?? 4.5
    }

    var birthDateDisplay: (dateText: String, ageText: String) {
        guard let millis = birthMillis else {
            return ("생년월일 미등록", "나이 미등록")
        }
        let date = Date(timeIntervalSince1970: Double(millis) / 1000.0)
        let cal = Calendar.current
        let ageComponents = cal.dateComponents([.year], from: date, to: Date())
        let age = max(0, ageComponents.year ?? 0)
        return (BaldongDateFormatters.koreanYMD(date), "\(age)살")
    }
}

// MARK: - 예약 오더 모델 (Firestore orders 컬렉션 & Android BookingItem 1:1 호환)
struct BookingItem: Identifiable, Encodable, Hashable {
    var id: String
    var userId: String = ""
    var userEmail: String = ""
    var serviceTrim: String = ServiceTrim.reserved.rawValue
    var serviceType: String = "병원 진료 동행"
    var species: String = "강아지"
    var petName: String
    var ownerName: String
    var ownerPhone: String
    var pickupAddress: String
    var hospitalName: String
    var time: String
    var status: String = "예약 확정 (배차 대기)"
    var dispatchStatus: String = "배차 대기"
    var assignedGuardName: String = ""
    var dispatchRejectReason: String = ""
    var vehicleInfo: String = "발동 케어카 (펫전용차)"
    var symptomNote: String = ""
    var estimatedPrice: String = "35,000원 (가결제)"
    var waitingPackageHours: Int = 0 // 0: 기본 30분 무료, 2: 총 2시간(20,000원), 3: 총 3시간(35,000원)
    var isCompleted: Bool = false
    var doctorNote: String = ""
    var prescription: String = ""
    var bodycamLiveUrl: String = ""
    var usedPoints: Int = 0
    var couponId: String = ""
    var multiPetDiscountAmount: Int = 0
    var selectedPetList: String = ""
    var familyPhone: String = ""
    var petTags: String = ""
    var vetQuestions: String = ""
    var vetAnswers: String = ""
    var trackingToken: String = ""
    var estimatedRoundTripKm: Double = 0.0
    var distanceSurcharge: Int = 0
    var proxyConsentAgreed: Bool = false
    var vetFeeApprovalLimit: String = ""
    var proxySignatureDataUrl: String = ""
    var proxySignedAt: Int64 = 0
    var pickupSafetyChecklist: String = ""
    var pickupSafetyNote: String = ""
    var cancelReason: String = ""
    var receiptImageUris: [String] = []
    var prescriptionImageUris: [String] = []
    var handoffSignatureName: String = ""
    var handoffSignedAt: Int64 = 0
    var doorlockLiabilityAgreed: Bool = false
    var doorlockSignatureDataUrl: String = ""
    var doorlockSignedAt: Int64 = 0
    var encryptedDoorlock: String = ""
    var doorlockPurged: Bool = false
    var isSettled: Bool = false
    var extraWaitingMinutes: Int = 0
    var extraFeeAmount: Int = 0
    var extraFeeReason: String = ""
    var extraFeePaid: Bool = false
    var extraFeePaymentKey: String = ""
    var extraFeePaidAt: Int64 = 0
    var hospitalArrivedAt: Int64 = 0
    var pickupPhotoUri: String = ""
    var returnPhotoUri: String = ""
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
        let suffix = UUID().uuidString.replacingOccurrences(of: "-", with: "").prefix(4).uppercased()
        return "\(BaldongDateFormatters.compactTimestamp(Date()))-\(suffix)"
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

// MARK: - 생생 이용 후기 모델 (Android ReviewItem 동일)
struct ReviewItem: Identifiable, Encodable, Hashable {
    var id: String = UUID().uuidString
    var authorName: String
    var petInfo: String
    var rating: Int
    var serviceType: String
    var content: String
    var dateText: String
    var photoDataUri: String = ""
}

// MARK: - 포인트 적립/차감 내역 모델 (Android PointLog 동일)
struct PointLog: Identifiable, Codable, Hashable {
    var id: String = UUID().uuidString
    var title: String
    var amount: Int
    var dateText: String
    var expireDateText: String
    var isEarned: Bool
}

// MARK: - 투약 / 예방접종 / 의료 가계부 모델 (Android PetCareAndHospitalScreens 동일)
struct MedicationItem: Identifiable, Codable, Hashable {
    var id: String = UUID().uuidString
    var name: String
    var time: String
    var dosage: String
    var note: String = ""
    var isTaken: Bool = false
}

struct VaccineScheduleItem: Identifiable, Codable, Hashable {
    var id: String = UUID().uuidString
    var vaccineName: String
    var targetDate: String
    var cycle: String
    var dDay: Int
    var description: String
    var isCompleted: Bool = false

    /// 날짜 형식(yyyy.MM.dd / yyyy-MM-dd)이 있으면 오늘 기준으로 동적 D-Day 계산, 음수 시 D+N 표기
    var resolvedDDay: Int {
        let trimmed = targetDate.trimmingCharacters(in: .whitespacesAndNewlines)
        if let date = BaldongDateFormatters.parseYMD(trimmed) {
            let cal = Calendar.current
            let startToday = cal.startOfDay(for: Date())
            let startTarget = cal.startOfDay(for: date)
            return cal.dateComponents([.day], from: startToday, to: startTarget).day ?? dDay
        }
        return dDay
    }

    var dDayBadgeText: String {
        if isCompleted { return "완료" }
        let days = resolvedDDay
        if days == 0 { return "D-Day" }
        if days < 0 { return "D+\(abs(days))" }
        return "D-\(days)"
    }
}

struct PetExpenseItem: Identifiable, Codable, Hashable {
    var id: String = UUID().uuidString
    var title: String
    var category: String = "🏥 병원 진료비"
    var amount: Int
    var dateText: String
    var hospitalOrStore: String
    var note: String = ""
}

// MARK: - 1초 재예약 / 원터치 프리필 모델
struct QuickBookingPrefill: Equatable {
    var hospitalName: String = ""
    var pickupAddress: String = ""
    var pickupDetailAddress: String = ""
    var symptomNote: String = ""
    var trim: ServiceTrim = .reserved
    var waitingPackageHours: Int = 0
    var bannerMessage: String = ""
}

// MARK: - 보호자 & 계정 프로필 (Android PersistentStorageManager 호환)
struct GuardianProfile: Encodable, Equatable {
    var userId: String = ""
    var userEmail: String = ""
    var provider: String = "iOS"
    var ownerName: String = ""
    var ownerPhone: String = ""
    var pickupAddress: String = ""
    var detailAddress: String = ""
    var points: Int = 1000
    var referralCode: String = ""
    var pushEnabled: Bool = true
    var isLargeFontMode: Bool = false
    var lastRouletteDate: String = ""
    var referralRedeemed: Bool = false
    var storeReviewClaimed: Bool = false
    var isIdentityVerified: Bool = false

    /// "[46720] 부산광역시 ..." 형식에서 5자리 우편번호 추출
    var extractedZipCode: String {
        let trimmed = pickupAddress.trimmingCharacters(in: .whitespacesAndNewlines)
        guard trimmed.hasPrefix("["), let closeIdx = trimmed.firstIndex(of: "]") else { return "" }
        let inside = String(trimmed[trimmed.index(after: trimmed.startIndex)..<closeIdx])
            .trimmingCharacters(in: .whitespacesAndNewlines)
        return inside.allSatisfy({ $0.isNumber }) ? inside : ""
    }
}

// MARK: - 가드 SOS 알림 모델 (Admin Dashboard 연동 — Android AdminOpsSyncManager 1:1)
struct GuardSosAlertItem: Identifiable, Hashable {
    let id: String
    let guardName: String
    let carPlate: String
    let reason: String
    let lat: Double
    let lng: Double
    let status: String
    let createdAt: Int64
    var resolvedAt: Int64 = 0
    var resolvedBy: String = ""

    var isActive: Bool {
        let up = status.uppercased()
        return !status.contains("완료") && !status.contains("해제") && up != "RESOLVED"
    }
}

// MARK: - 관리자 전용 구조화 회원 모델 (Android AdminCloudUser 1:1)
struct AdminCloudUser: Identifiable, Hashable {
    var id: String { docId }
    let docId: String
    let name: String
    let phone: String
    let email: String
    let provider: String
    let address: String
    let petSummary: String
    let points: Int
}

// MARK: - 가드 주간 정산 입금 신청 모델 (Android GuardSettlementRequest 1:1)
struct GuardSettlementRequestItem: Identifiable, Hashable {
    let id: String
    let guardName: String
    let carPlate: String
    let bankAccount: String
    let grossAmount: Int
    let netAmount: Int
    let orderCount: Int
    let status: String
    let requestedAt: Int64

    var isPending: Bool {
        status == "입금 대기"
    }

    var isApproved: Bool {
        status.contains("완료") || status.contains("승인")
    }
}

// MARK: - 할인 쿠폰 모델 (Android CouponItem 1:1)
struct CouponItem: Identifiable, Codable, Hashable {
    var id: String
    var title: String
    var discountAmount: Int
    var minOrderAmount: Int
    var validUntil: String
    var isUsed: Bool

    init(
        id: String = String(Int64(Date().timeIntervalSince1970 * 1000)),
        title: String,
        discountAmount: Int,
        minOrderAmount: Int = 30000,
        validUntil: String = "2027.12.31",
        isUsed: Bool = false
    ) {
        self.id = id
        self.title = title
        self.discountAmount = discountAmount
        self.minOrderAmount = minOrderAmount
        self.validUntil = validUntil
        self.isUsed = isUsed
    }

    enum CodingKeys: String, CodingKey {
        case id, title, discountAmount, minOrderAmount, validUntil, isUsed
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(String.self, forKey: .id) ?? UUID().uuidString
        title = try c.decodeIfPresent(String.self, forKey: .title) ?? "할인 쿠폰"
        discountAmount = try c.decodeIfPresent(Int.self, forKey: .discountAmount) ?? 0
        minOrderAmount = try c.decodeIfPresent(Int.self, forKey: .minOrderAmount) ?? 30000
        validUntil = try c.decodeIfPresent(String.self, forKey: .validUntil) ?? "2027.12.31"
        isUsed = try c.decodeIfPresent(Bool.self, forKey: .isUsed) ?? false
    }
}

// MARK: - 가드 실시간 위치 모델
struct GuardLiveLocation: Identifiable, Hashable {
    let id: String
    let guardName: String
    let carPlate: String
    let lat: Double
    let lng: Double
    let isOnline: Bool
    let status: String
    let updatedAt: Int64
    let isOnDuty: Bool
    let serviceDistricts: [String]

    init(
        id: String,
        guardName: String,
        carPlate: String,
        lat: Double,
        lng: Double,
        isOnline: Bool,
        status: String,
        updatedAt: Int64,
        isOnDuty: Bool = true,
        serviceDistricts: [String] = ["부산 전체"]
    ) {
        self.id = id
        self.guardName = guardName
        self.carPlate = carPlate
        self.lat = lat
        self.lng = lng
        self.isOnline = isOnline
        self.status = status
        self.updatedAt = updatedAt
        self.isOnDuty = isOnDuty
        self.serviceDistricts = serviceDistricts.isEmpty ? ["부산 전체"] : serviceDistricts
    }
}

// MARK: - 요금 계산 엔진 (Android BookingPricingEngine.kt 100% 동일)
struct PriceBreakdown {
    let basePrice: Int
    let multiPetAddOn: Int
    let waitingPackagePrice: Int
    let weightSurcharge: Int
    let distanceSurcharge: Int
    let couponDiscount: Int
    let appliedPoints: Int
    let finalPayableAmount: Int

    var grossTotal: Int {
        basePrice + multiPetAddOn + waitingPackagePrice + weightSurcharge + distanceSurcharge
    }
}

enum BookingPricingEngine {
    static let baseFreeWaitingMinutes: Int = 30
    static let waitingPackage2hPrice: Int = 20_000 // 기본 30분 포함 총 2시간(120분) 보장
    static let waitingPackage3hPrice: Int = 35_000 // 기본 30분 포함 총 3시간(180분) 보장
    static let extraWaitPer10Min: Int = 3_000
    static let extraWaitPer30Min: Int = 8_000

    static func waitingPackagePrice(for waitingPackageHours: Int) -> Int {
        switch waitingPackageHours {
        case 2: return waitingPackage2hPrice
        case 3: return waitingPackage3hPrice
        default: return 0
        }
    }

    /// 기본 포함 또는 대기 패키지 선택 시 보장되는 총 병원 대기시간(분) (Android 100% 동일)
    static func includedWaitingMinutes(for waitingPackageHours: Int) -> Int {
        switch waitingPackageHours {
        case 2: return 120
        case 3: return 180
        default: return baseFreeWaitingMinutes
        }
    }

    /// 보장 대기시간 초과분(분)에 대한 공정 요금 계산 (10분당 3,000원 / 30분당 8,000원 상한 — Android 100% 동일)
    static func calculateExtraWaitingFee(overtimeMinutes: Int) -> Int {
        guard overtimeMinutes > 0 else { return 0 }
        let blocks30 = overtimeMinutes / 30
        let rem = overtimeMinutes % 30
        let remFee = rem == 0 ? 0 : min(extraWaitPer30Min, ((rem + 9) / 10) * extraWaitPer10Min)
        return (blocks30 * extraWaitPer30Min) + remFee
    }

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
        default: return "12.1kg 이상 (+10,000원 중·대형견)"
        }
    }

    static func weightRangeLabel(for weightKg: Double) -> String {
        switch weightKg {
        case ...5.0: return "5.0kg 이하"
        case ...8.0: return "5.1~8.0kg"
        case ...12.0: return "8.1~12.0kg"
        default: return "12.1kg 이상 · 중·대형견"
        }
    }

    static func calculate(
        trim: ServiceTrim,
        petCount: Int,
        waitingPackageHours: Int,
        petWeightKg: Double,
        distanceSurcharge: Int = 0,
        couponDiscount: Int = 0,
        requestedPoints: Int = 0,
        availablePoints: Int = 0
    ) -> PriceBreakdown {
        let base = trim.basePrice
        let extraPets = max(0, petCount - 1)
        let perExtra = (trim == .emergency) ? 25_000 : 15_000
        let multiPet = extraPets * perExtra
        let waiting = waitingPackagePrice(for: waitingPackageHours)
        let weight = weightSurcharge(for: petWeightKg)
        let safeDist = max(0, distanceSurcharge)
        let gross = base + multiPet + waiting + weight + safeDist
        let safeCoupon = min(max(0, couponDiscount), gross)
        let afterCoupon = max(0, gross - safeCoupon)
        let maxUsable = min(max(0, availablePoints), afterCoupon)
        let safePoints = min(max(0, requestedPoints), maxUsable)
        let finalPayable = max(0, afterCoupon - safePoints)

        return PriceBreakdown(
            basePrice: base,
            multiPetAddOn: multiPet,
            waitingPackagePrice: waiting,
            weightSurcharge: weight,
            distanceSurcharge: safeDist,
            couponDiscount: safeCoupon,
            appliedPoints: safePoints,
            finalPayableAmount: finalPayable
        )
    }

    static func isFreeCancellationAllowed(status: String, isCompleted: Bool, dispatchStatus: String) -> Bool {
        if isCompleted { return false }
        let up = dispatchStatus.uppercased()
        if up == "ACCEPTED" || up == "CANCELLED" || up == "REFUNDED"
            || dispatchStatus.contains("수락") || dispatchStatus.contains("취소") || dispatchStatus.contains("환불") {
            return false
        }
        let started = ["출발", "픽업", "도착", "진료", "이동", "귀가", "수락", "배차 확정", "취소", "환불"]
        if started.contains(where: { status.contains($0) }) { return false }
        return status.contains("대기") || status.contains("접수") || status == "예약 확정 (배차 완료)"
    }

    static func isFreeCancellationAllowed(order: BookingItem) -> Bool {
        if order.isCancelled { return false }
        return isFreeCancellationAllowed(
            status: order.status,
            isCompleted: order.isCompleted,
            dispatchStatus: order.dispatchStatus
        )
    }

    private static let refundPointsRegex = try? NSRegularExpression(pattern: #"포인트\s*([\d,]+)\s*P"#)
    private static let wonAmountRegex = try? NSRegularExpression(pattern: #"([0-9][0-9,]*)\s*원"#)
    private static let bracketTagRegex = try? NSRegularExpression(pattern: #"\[[^\]]*\]"#)
    private static let numberTokenRegex = try? NSRegularExpression(pattern: #"[0-9][0-9,]*"#)

    /// 예약 취소·환불 시 환원할 포인트 계산 (명시적 필드 우선, 레거시 메모 정규식 폴백 — Android 1:1)
    static func calculateRefundPoints(usedPoints: Int, symptomNote: String) -> Int {
        if usedPoints > 0 { return usedPoints }
        if let regex = refundPointsRegex,
           let match = regex.firstMatch(in: symptomNote, range: NSRange(symptomNote.startIndex..., in: symptomNote)),
           let r1 = Range(match.range(at: 1), in: symptomNote) {
            let cleaned = symptomNote[r1].replacingOccurrences(of: ",", with: "")
            return max(0, Int(cleaned) ?? 0)
        }
        return 0
    }

    /// estimatedPrice 문자열에서 실제 원화 금액만 정확히 추출 (예: "[토스페이 · 미결제] 35,000원" -> 35000)
    static func parseWonAmount(from estimatedPrice: String, fallback: Int = 35_000) -> Int {
        let trimmed = estimatedPrice.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return fallback }
        if let regex = wonAmountRegex,
           let match = regex.firstMatch(in: trimmed, range: NSRange(trimmed.startIndex..., in: trimmed)),
           let range = Range(match.range(at: 1), in: trimmed) {
            let digits = trimmed[range].filter { $0.isNumber }
            if let value = Int(digits) {
                return value
            }
        }
        // "원" 표기가 없는 레거시 문자열 폴백: 대괄호 태그 제거 후 마지막 숫자 토큰만 사용
        let withoutBrackets: String
        if let regex = bracketTagRegex {
            withoutBrackets = regex.stringByReplacingMatches(
                in: trimmed,
                range: NSRange(trimmed.startIndex..., in: trimmed),
                withTemplate: " "
            )
        } else {
            withoutBrackets = trimmed
        }
        if let regex = numberTokenRegex,
           let match = regex.matches(in: withoutBrackets, range: NSRange(withoutBrackets.startIndex..., in: withoutBrackets)).last,
           let range = Range(match.range, in: withoutBrackets) {
            let digits = withoutBrackets[range].filter { $0.isNumber }
            if let value = Int(digits) {
                return value
            }
        }
        return fallback
    }

    /// 0원·미결제 테스트 오더 여부 판별 (가드 정산 대상 제외 — Android isGuardTestOrder 1:1)
    static func isGuardTestOrder(_ order: BookingItem) -> Bool {
        let price = order.estimatedPrice
        let note = order.symptomNote
        return price.contains("미결제") ||
            price.contains("테스트") ||
            note.contains("미결제테스트") ||
            note.contains("테스트 예약") ||
            parseWonAmount(from: price, fallback: 0) <= 0
    }

    /// 가드 정산 기준 총 결제액 (기본 결제액 + 결제 완료된 추가 요금 — Android calculateGuardOrderGrossAmount 1:1)
    static func guardOrderGrossWon(_ order: BookingItem) -> Int {
        if isGuardTestOrder(order) { return 0 }
        let base = parseWonAmount(from: order.estimatedPrice, fallback: 0)
        let paidExtra = (order.extraFeeAmount > 0 && order.extraFeePaid) ? order.extraFeeAmount : 0
        return base + paidExtra
    }

    /// 💰 가드 최종 실수령액 (기본 80% · 10km 초과 거리요금 90% 우대 — Android calculateGuardOrderNetPayout 1:1)
    static func guardOrderNetPayoutWon(_ order: BookingItem) -> Int {
        let gross = guardOrderGrossWon(order)
        if gross <= 0 { return 0 }
        let distPart = min(gross, max(0, order.distanceSurcharge))
        let basePart = max(0, gross - distPart)
        return Int(Double(basePart) * 0.80) + Int(Double(distPart) * 0.90)
    }
}

// MARK: - 관리자 / 가드 Salted SHA-256 인증 헬퍼 (Android AuthSecurityHelper.kt 100% 동일)
struct GuardAccountProfile: Identifiable, Hashable {
    var id: String
    var loginIds: [String]
    var name: String
    var title: String
    var phone: String
    var plateNumber: String
    var vehicleLabel: String
    var passwordHash: String = ""
    var customPinPlain: String = ""
    var bankAccount: String = ""
    var netEarningsOverride: Int? = nil
    var isDeleted: Bool = false
    var isOnDuty: Bool = true
    var serviceDistricts: [String] = ["부산 전체"]
}

enum AuthSecurityHelper {
    static let officialSupportPhone = "010-3786-5394"
    static let officialSupportHours = "연중무휴 09:00 ~ 19:00"
    private static let authSalt = "BaldongAuthSalt#2026!"

    private static let adminAccounts: [(id: String, name: String, hash: String)] = [
        ("k7turbo", "최지훈 대표님", "0377f16aa9957625571631b4d985d5d55aee1ff5c88e72b62919e21c5952a0f7"),
        ("seonha2525", "이선하 대표님", "68d1c21af0e9fff5ecc1482d35e95a79563000493346681556984bafa7137b9b")
    ]

    private static let guardCommonHash = "9c737949e0aaadf077b21f76be89408f24804bbb99893b4dff9533c4614c7642"

    static var guardDirectory: [GuardAccountProfile] = [
        GuardAccountProfile(
            id: "guard1",
            loginIds: ["driver", "guard1"],
            name: "박찬헌 가드",
            title: "발자국동행 전담 케어 가드 1호",
            phone: officialSupportPhone,
            plateNumber: "부산 38가 5394",
            vehicleLabel: "발동 케어카 1호 (부산 38가 5394)"
        ),
        GuardAccountProfile(
            id: "guard2",
            loginIds: ["guard2"],
            name: "김민수 가드",
            title: "발자국동행 전담 케어 가드 2호",
            phone: officialSupportPhone,
            plateNumber: "부산 42나 7721",
            vehicleLabel: "발동 케어카 2호 (부산 42나 7721)"
        ),
        GuardAccountProfile(
            id: "guard3",
            loginIds: ["guard3"],
            name: "이지은 가드",
            title: "발자국동행 전담 케어 가드 3호",
            phone: officialSupportPhone,
            plateNumber: "부산 60수 8888",
            vehicleLabel: "발동 케어카 3호 (부산 60수 8888)"
        )
    ]

    static func sha256Salted(keyId: String, password: String) -> String {
        let raw = "\(authSalt)|\(keyId)|\(password)"
        let digest = SHA256.hash(data: Data(raw.utf8))
        return digest.map { String(format: "%02x", $0) }.joined()
    }

    static func verifyAdmin(id: String, password: String) -> String? {
        let cleanId = id.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanPw = password.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let account = adminAccounts.first(where: { $0.id == cleanId }) else { return nil }
        return sha256Salted(keyId: cleanId, password: cleanPw) == account.hash ? account.name : nil
    }

    static let fallbackGuardProfile = GuardAccountProfile(
        id: "guard1",
        loginIds: ["guard1", "driver"],
        name: "박찬헌 가드",
        title: "발자국동행 대표 수석 케어 가드 1호",
        phone: officialSupportPhone,
        plateNumber: "부산 38가 5394",
        vehicleLabel: "발동 케어카 1호 (부산 38가 5394)"
    )

    static var primaryDispatchGuard: GuardAccountProfile {
        guardDirectory.first(where: { !$0.isDeleted && ($0.id.caseInsensitiveCompare("guard1") == .orderedSame) })
            ?? guardDirectory.first(where: { !$0.isDeleted })
            ?? fallbackGuardProfile
    }

    static func isSafeFirestoreDocumentId(_ raw: String) -> Bool {
        let clean = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty, clean.count <= 256 else { return false }
        if clean == "." || clean == ".." { return false }
        if clean.contains("/") { return false }
        if clean.hasPrefix("__") && clean.hasSuffix("__") { return false }
        return true
    }

    static func isValidEmail(_ raw: String) -> Bool {
        let clean = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard isSafeFirestoreDocumentId(clean) else { return false }
        let pattern = #"^[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}$"#
        return clean.range(of: pattern, options: .regularExpression) != nil
    }

    static func verifyGuard(id: String, password: String) -> GuardAccountProfile? {
        let cleanId = id.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanPw = password.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanId.isEmpty, !cleanPw.isEmpty else { return nil }

        guard let profile = guardDirectory.first(where: { g in
            !g.isDeleted && (
                g.id.caseInsensitiveCompare(cleanId) == .orderedSame ||
                g.loginIds.contains(where: { $0.caseInsensitiveCompare(cleanId) == .orderedSame })
            )
        }) else { return nil }

        let hasCustomAuth = !profile.passwordHash.isEmpty || !profile.customPinPlain.isEmpty
        if hasCustomAuth {
            if !profile.passwordHash.isEmpty {
                let byCanonicalId = sha256Salted(keyId: profile.id.lowercased(), password: cleanPw)
                let byInputId = sha256Salted(keyId: cleanId.lowercased(), password: cleanPw)
                let common = sha256Salted(keyId: "guard_common", password: cleanPw)
                if profile.passwordHash == byCanonicalId || profile.passwordHash == byInputId || profile.passwordHash == common {
                    return profile
                }
            }
            if !profile.customPinPlain.isEmpty && profile.customPinPlain == cleanPw {
                return profile
            }
            return nil
        }

        if sha256Salted(keyId: "guard_common", password: cleanPw) == guardCommonHash {
            return profile
        }
        return nil
    }

    static func resolveGuardForBooking(assignedGuardName: String, vehicleInfo: String) -> GuardAccountProfile {
        let cleanName = assignedGuardName.trimmingCharacters(in: .whitespacesAndNewlines)
        if !cleanName.isEmpty {
            let shortClean = cleanName.replacingOccurrences(of: "가드", with: "").trimmingCharacters(in: .whitespacesAndNewlines)
            if let found = guardDirectory.first(where: { g in
                let gShort = g.name.replacingOccurrences(of: "가드", with: "").trimmingCharacters(in: .whitespacesAndNewlines)
                return g.name == cleanName || (!gShort.isEmpty && (cleanName.contains(gShort) || gShort.contains(shortClean)))
            }) {
                return found
            }
        }
        return guardDirectory.first ?? fallbackGuardProfile
    }

    static func mergeCloudGuards(_ cloudGuards: [GuardAccountProfile]) {
        guard !cloudGuards.isEmpty else { return }
        var merged = guardDirectory
        for cloud in cloudGuards {
            if cloud.isDeleted {
                merged.removeAll { $0.id.caseInsensitiveCompare(cloud.id) == .orderedSame }
                continue
            }
            if let idx = merged.firstIndex(where: { $0.id.caseInsensitiveCompare(cloud.id) == .orderedSame }) {
                var base = merged[idx]
                if !cloud.name.isEmpty { base.name = cloud.name }
                if !cloud.phone.isEmpty { base.phone = cloud.phone }
                if !cloud.plateNumber.isEmpty {
                    base.plateNumber = cloud.plateNumber
                    base.vehicleLabel = "발동 케어카 (\(cloud.plateNumber))"
                }
                if !cloud.passwordHash.isEmpty { base.passwordHash = cloud.passwordHash }
                if !cloud.customPinPlain.isEmpty { base.customPinPlain = cloud.customPinPlain }
                if !cloud.bankAccount.isEmpty { base.bankAccount = cloud.bankAccount }
                if let net = cloud.netEarningsOverride { base.netEarningsOverride = net }
                base.isOnDuty = cloud.isOnDuty
                if !cloud.serviceDistricts.isEmpty { base.serviceDistricts = cloud.serviceDistricts }
                merged[idx] = base
            } else if !cloud.name.isEmpty {
                merged.append(cloud)
            }
        }
        guardDirectory = merged.isEmpty ? [fallbackGuardProfile] : merged
    }
}

// MARK: - 거리 자동 계산 & 왕복 추가 요금 엔진 (Android HospitalDistanceEngine 100% 동일 · 카카오내비 추천 경로 사전 확정 정찰제)
struct DistanceEstimate: Equatable {
    let oneWayKm: Double
    let roundTripKm: Double
    let excessKm: Double
    let surchargeWon: Int
    let estimatedOneWayMinutes: Int
    var isRealNavi: Bool = false
    var sourceLabel: String = "오프라인 추정 거리"
    var estimatedRoundTripToll: Int = 0
}

private actor DrivingRouteCache {
    static let shared = DrivingRouteCache()
    private var storage: [String: DistanceEstimate] = [:]

    func get(_ key: String) -> DistanceEstimate? {
        storage[key]
    }

    func set(_ key: String, value: DistanceEstimate) {
        if storage.count > 150 {
            storage.removeAll()
        }
        storage[key] = value
    }
}

enum HospitalDistanceEngine {
    static let freeRoundTripKm: Double = 10.0
    static let extraWonPerKm: Int = 850
    private static let roadDetourFactor: Double = 1.32
    private static let estimateEndpoint = "https://asia-northeast3-forpetapp-c603e.cloudfunctions.net/estimateDrivingRoute"

    /// Haversine 직선 거리 (km)
    static func straightDistanceKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double) -> Double {
        guard lat1 > 1.0, lng1 > 1.0, lat2 > 1.0, lng2 > 1.0 else { return 0.0 }
        let r = 6371.0
        let dLat = (lat2 - lat1) * .pi / 180.0
        let dLng = (lng2 - lng1) * .pi / 180.0
        let a = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1 * .pi / 180.0) * cos(lat2 * .pi / 180.0) *
            sin(dLng / 2) * sin(dLng / 2)
        let c = 2 * atan2(sqrt(a), sqrt(max(0, 1 - a)))
        return r * c
    }

    /// 편도 실주행 거리(km)로 왕복 거리·10km 초과분·사전 확정 추가요금(850원/km · 100원 단위 반올림) 산정
    static func calculateFareFromOneWayKm(
        oneWayKmRaw: Double,
        estimatedOneWayMinutes: Int,
        isRealNavi: Bool = true,
        sourceLabel: String = "카카오내비 추천 경로 기준",
        estimatedRoundTripToll: Int = 0
    ) -> DistanceEstimate {
        let oneWay = (max(0.5, oneWayKmRaw) * 10.0).rounded() / 10.0
        let roundTrip = (oneWay * 2.0 * 10.0).rounded() / 10.0
        let excess = (max(0.0, roundTrip - freeRoundTripKm) * 10.0).rounded() / 10.0
        let rawSurcharge = excess * Double(extraWonPerKm)
        let surcharge = excess <= 0.0 ? 0 : max(100, Int((rawSurcharge / 100.0).rounded()) * 100)
        return DistanceEstimate(
            oneWayKm: oneWay,
            roundTripKm: roundTrip,
            excessKm: excess,
            surchargeWon: surcharge,
            estimatedOneWayMinutes: max(2, estimatedOneWayMinutes),
            isRealNavi: isRealNavi,
            sourceLabel: sourceLabel,
            estimatedRoundTripToll: max(0, estimatedRoundTripToll)
        )
    }

    /// 오프라인/즉시 미리보기용 보정 왕복 거리 & 10km 초과 시 km당 +850원 산정 (Android 100% 동일: 굴곡 1.32, 100원 단위 반올림)
    static func estimateRoundTrip(fromLat: Double, fromLng: Double, toHospital: HospitalInfo) -> DistanceEstimate {
        let straight = straightDistanceKm(lat1: fromLat, lng1: fromLng, lat2: toHospital.lat, lng2: toHospital.lng)
        let oneWayRaw = max(0.5, straight * roadDetourFactor)
        let oneWayMinutes = max(2, Int((oneWayRaw / 26.0 * 60.0).rounded()))
        return calculateFareFromOneWayKm(
            oneWayKmRaw: oneWayRaw,
            estimatedOneWayMinutes: oneWayMinutes,
            isRealNavi: false,
            sourceLabel: "오프라인 추정 거리",
            estimatedRoundTripToll: 0
        )
    }

    /// 🧭 Cloud Functions 실주행 내비 경로 조회 (카카오내비 추천 경로 우선 → OSRM 실도로 자동 백업 → 오프라인 폴백)
    static func fetchRealDrivingEstimate(
        pickupAddress: String,
        pickupLat: Double,
        pickupLng: Double,
        toHospital hospital: HospitalInfo,
        isExactAddress: Bool = true
    ) async -> DistanceEstimate {
        let fallback = estimateRoundTrip(fromLat: pickupLat, fromLng: pickupLng, toHospital: hospital)
        let cleanAddr = pickupAddress.trimmingCharacters(in: .whitespacesAndNewlines)
        let keyLat = String(format: "%.4f", pickupLat)
        let keyLng = String(format: "%.4f", pickupLng)
        let cacheKey = "\(cleanAddr)|\(keyLat),\(keyLng)->\(hospital.name)|\(hospital.lat),\(hospital.lng)"

        if let cached = await DrivingRouteCache.shared.get(cacheKey) {
            return cached
        }
        guard let url = URL(string: estimateEndpoint) else { return fallback }

        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.timeoutInterval = 5.5
        request.setValue("application/json; charset=utf-8", forHTTPHeaderField: "Content-Type")

        let body: [String: Any] = [
            "data": [
                "pickupAddress": cleanAddr,
                "pickupLat": pickupLat,
                "pickupLng": pickupLng,
                "hospitalName": hospital.name,
                "hospitalAddress": hospital.address,
                "hospitalLat": hospital.lat,
                "hospitalLng": hospital.lng,
                "isExactAddress": isExactAddress
            ]
        ]
        guard let jsonData = try? JSONSerialization.data(withJSONObject: body) else { return fallback }
        request.httpBody = jsonData

        do {
            let (data, response) = try await URLSession.shared.data(for: request)
            guard let http = response as? HTTPURLResponse, (200...299).contains(http.statusCode),
                  let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
                  let r = (root["result"] as? [String: Any]) ?? (root["data"] as? [String: Any]) else {
                return fallback
            }
            if let oneWayKm = (r["oneWayRoadKm"] as? NSNumber)?.doubleValue, oneWayKm > 0.0 {
                let mins = (r["estimatedOneWayMinutes"] as? NSNumber)?.intValue ?? fallback.estimatedOneWayMinutes
                let isReal = (r["isRealNavi"] as? Bool) ?? true
                let label = (r["sourceLabel"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines)
                let toll = (r["estimatedRoundTripToll"] as? NSNumber)?.intValue ?? 0
                let est = calculateFareFromOneWayKm(
                    oneWayKmRaw: oneWayKm,
                    estimatedOneWayMinutes: mins,
                    isRealNavi: isReal,
                    sourceLabel: (label?.isEmpty == false ? label! : "카카오내비 추천 경로 기준"),
                    estimatedRoundTripToll: toll
                )
                await DrivingRouteCache.shared.set(cacheKey, value: est)
                return est
            }
        } catch {
            // 네트워크 일시 오류 시 즉시 오프라인 추정값 반환
        }
        return fallback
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


// MARK: - 하위 호환 Codable 확장 (신규 필드 추가 시 무손실 복원 + Android imageUriStr ↔ iOS photoDataUri 100% 양방향 호환)
extension PetProfile: Codable {
    private enum CodingKeys: String, CodingKey {
        case id, species, name, ownerRealName, type, gender, neutered, isRegistered, weight, hospital, symptoms, birthMillis, petTags, photoDataUri, imageUriStr
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(String.self, forKey: .id) ?? UUID().uuidString
        species = try c.decodeIfPresent(String.self, forKey: .species) ?? "강아지"
        name = try c.decodeIfPresent(String.self, forKey: .name) ?? ""
        let rawOwner = (try c.decodeIfPresent(String.self, forKey: .ownerRealName) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        ownerRealName = rawOwner == "홍길동" ? "" : rawOwner
        type = try c.decodeIfPresent(String.self, forKey: .type) ?? ""
        gender = try c.decodeIfPresent(String.self, forKey: .gender) ?? "남아"
        neutered = try c.decodeIfPresent(Bool.self, forKey: .neutered) ?? true
        isRegistered = try c.decodeIfPresent(Bool.self, forKey: .isRegistered) ?? false
        weight = try c.decodeIfPresent(String.self, forKey: .weight) ?? ""
        hospital = try c.decodeIfPresent(String.self, forKey: .hospital) ?? ""
        symptoms = try c.decodeIfPresent(String.self, forKey: .symptoms) ?? ""
        birthMillis = try c.decodeIfPresent(Int64.self, forKey: .birthMillis)
        petTags = try c.decodeIfPresent(String.self, forKey: .petTags) ?? ""
        let iosPhoto = (try? c.decodeIfPresent(String.self, forKey: .photoDataUri)) ?? ""
        let androidPhoto = (try? c.decodeIfPresent(String.self, forKey: .imageUriStr)) ?? ""
        photoDataUri = !iosPhoto.isEmpty ? iosPhoto : androidPhoto
    }

    func encode(to encoder: Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        try c.encode(id, forKey: .id)
        try c.encode(species, forKey: .species)
        try c.encode(name, forKey: .name)
        try c.encode(ownerRealName == "홍길동" ? "" : ownerRealName, forKey: .ownerRealName)
        try c.encode(type, forKey: .type)
        try c.encode(gender, forKey: .gender)
        try c.encode(neutered, forKey: .neutered)
        try c.encode(isRegistered, forKey: .isRegistered)
        try c.encode(weight, forKey: .weight)
        try c.encode(hospital, forKey: .hospital)
        try c.encode(symptoms, forKey: .symptoms)
        try c.encodeIfPresent(birthMillis, forKey: .birthMillis)
        try c.encode(petTags, forKey: .petTags)
        try c.encode(photoDataUri, forKey: .photoDataUri)
    }
}

extension BookingItem: Decodable {
    private enum CodingKeys: String, CodingKey {
        case id, userId, userEmail, serviceTrim, serviceType, species, petName, ownerName, ownerPhone
        case pickupAddress, hospitalName, time, status, dispatchStatus, assignedGuardName, dispatchRejectReason
        case vehicleInfo, symptomNote, estimatedPrice, waitingPackageHours, isCompleted, doctorNote, prescription
        case bodycamLiveUrl, usedPoints, couponId, multiPetDiscountAmount, selectedPetList, familyPhone, petTags
        case vetQuestions, vetAnswers, trackingToken, estimatedRoundTripKm, distanceSurcharge, proxyConsentAgreed
        case vetFeeApprovalLimit, proxySignatureDataUrl, proxySignedAt, pickupSafetyChecklist, pickupSafetyNote, cancelReason
        case receiptImageUris, prescriptionImageUris, handoffSignatureName, handoffSignedAt
        case doorlockLiabilityAgreed, doorlockSignatureDataUrl, doorlockSignedAt
        case encryptedDoorlock, doorlockPurged, isSettled
        case extraWaitingMinutes, extraFeeAmount, extraFeeReason, extraFeePaid, extraFeePaymentKey, extraFeePaidAt
        case hospitalArrivedAt, pickupPhotoUri, returnPhotoUri
        case createdAt, updatedAt
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(String.self, forKey: .id) ?? BookingItem.generateOrderId()
        userId = try c.decodeIfPresent(String.self, forKey: .userId) ?? ""
        userEmail = try c.decodeIfPresent(String.self, forKey: .userEmail) ?? ""
        serviceTrim = try c.decodeIfPresent(String.self, forKey: .serviceTrim) ?? ServiceTrim.reserved.rawValue
        serviceType = try c.decodeIfPresent(String.self, forKey: .serviceType) ?? "병원 진료 동행"
        species = try c.decodeIfPresent(String.self, forKey: .species) ?? "강아지"
        petName = try c.decodeIfPresent(String.self, forKey: .petName) ?? "반려동물"
        ownerName = try c.decodeIfPresent(String.self, forKey: .ownerName) ?? "보호자님"
        ownerPhone = try c.decodeIfPresent(String.self, forKey: .ownerPhone) ?? ""
        pickupAddress = try c.decodeIfPresent(String.self, forKey: .pickupAddress) ?? ""
        hospitalName = try c.decodeIfPresent(String.self, forKey: .hospitalName) ?? "지정 병원"
        time = try c.decodeIfPresent(String.self, forKey: .time) ?? ""
        status = try c.decodeIfPresent(String.self, forKey: .status) ?? "예약 확정 (배차 대기)"
        dispatchStatus = try c.decodeIfPresent(String.self, forKey: .dispatchStatus) ?? "배차 대기"
        assignedGuardName = try c.decodeIfPresent(String.self, forKey: .assignedGuardName) ?? ""
        dispatchRejectReason = try c.decodeIfPresent(String.self, forKey: .dispatchRejectReason) ?? ""
        vehicleInfo = try c.decodeIfPresent(String.self, forKey: .vehicleInfo) ?? "발동 케어카 (펫전용차)"
        symptomNote = try c.decodeIfPresent(String.self, forKey: .symptomNote) ?? ""
        estimatedPrice = try c.decodeIfPresent(String.self, forKey: .estimatedPrice) ?? "35,000원 (가결제)"
        waitingPackageHours = try c.decodeIfPresent(Int.self, forKey: .waitingPackageHours) ?? 0
        isCompleted = try c.decodeIfPresent(Bool.self, forKey: .isCompleted) ?? false
        doctorNote = try c.decodeIfPresent(String.self, forKey: .doctorNote) ?? ""
        prescription = try c.decodeIfPresent(String.self, forKey: .prescription) ?? ""
        bodycamLiveUrl = try c.decodeIfPresent(String.self, forKey: .bodycamLiveUrl) ?? ""
        usedPoints = try c.decodeIfPresent(Int.self, forKey: .usedPoints) ?? 0
        couponId = try c.decodeIfPresent(String.self, forKey: .couponId) ?? ""
        multiPetDiscountAmount = try c.decodeIfPresent(Int.self, forKey: .multiPetDiscountAmount) ?? 0
        selectedPetList = try c.decodeIfPresent(String.self, forKey: .selectedPetList) ?? ""
        familyPhone = try c.decodeIfPresent(String.self, forKey: .familyPhone) ?? ""
        petTags = try c.decodeIfPresent(String.self, forKey: .petTags) ?? ""
        vetQuestions = try c.decodeIfPresent(String.self, forKey: .vetQuestions) ?? ""
        vetAnswers = try c.decodeIfPresent(String.self, forKey: .vetAnswers) ?? ""
        trackingToken = try c.decodeIfPresent(String.self, forKey: .trackingToken) ?? ""
        estimatedRoundTripKm = try c.decodeIfPresent(Double.self, forKey: .estimatedRoundTripKm) ?? 0.0
        distanceSurcharge = try c.decodeIfPresent(Int.self, forKey: .distanceSurcharge) ?? 0
        proxyConsentAgreed = try c.decodeIfPresent(Bool.self, forKey: .proxyConsentAgreed) ?? false
        vetFeeApprovalLimit = try c.decodeIfPresent(String.self, forKey: .vetFeeApprovalLimit) ?? ""
        proxySignatureDataUrl = try c.decodeIfPresent(String.self, forKey: .proxySignatureDataUrl) ?? ""
        proxySignedAt = try c.decodeIfPresent(Int64.self, forKey: .proxySignedAt) ?? 0
        pickupSafetyChecklist = try c.decodeIfPresent(String.self, forKey: .pickupSafetyChecklist) ?? ""
        pickupSafetyNote = try c.decodeIfPresent(String.self, forKey: .pickupSafetyNote) ?? ""
        cancelReason = try c.decodeIfPresent(String.self, forKey: .cancelReason) ?? ""
        receiptImageUris = try c.decodeIfPresent([String].self, forKey: .receiptImageUris) ?? []
        prescriptionImageUris = try c.decodeIfPresent([String].self, forKey: .prescriptionImageUris) ?? []
        handoffSignatureName = try c.decodeIfPresent(String.self, forKey: .handoffSignatureName) ?? ""
        handoffSignedAt = try c.decodeIfPresent(Int64.self, forKey: .handoffSignedAt) ?? 0
        doorlockLiabilityAgreed = try c.decodeIfPresent(Bool.self, forKey: .doorlockLiabilityAgreed) ?? false
        doorlockSignatureDataUrl = try c.decodeIfPresent(String.self, forKey: .doorlockSignatureDataUrl) ?? ""
        doorlockSignedAt = try c.decodeIfPresent(Int64.self, forKey: .doorlockSignedAt) ?? 0
        encryptedDoorlock = try c.decodeIfPresent(String.self, forKey: .encryptedDoorlock) ?? ""
        doorlockPurged = try c.decodeIfPresent(Bool.self, forKey: .doorlockPurged) ?? false
        isSettled = try c.decodeIfPresent(Bool.self, forKey: .isSettled) ?? false
        extraWaitingMinutes = try c.decodeIfPresent(Int.self, forKey: .extraWaitingMinutes) ?? 0
        extraFeeAmount = try c.decodeIfPresent(Int.self, forKey: .extraFeeAmount) ?? 0
        extraFeeReason = try c.decodeIfPresent(String.self, forKey: .extraFeeReason) ?? ""
        extraFeePaid = try c.decodeIfPresent(Bool.self, forKey: .extraFeePaid) ?? false
        extraFeePaymentKey = try c.decodeIfPresent(String.self, forKey: .extraFeePaymentKey) ?? ""
        extraFeePaidAt = try c.decodeIfPresent(Int64.self, forKey: .extraFeePaidAt) ?? 0
        hospitalArrivedAt = try c.decodeIfPresent(Int64.self, forKey: .hospitalArrivedAt) ?? 0
        pickupPhotoUri = try c.decodeIfPresent(String.self, forKey: .pickupPhotoUri) ?? ""
        returnPhotoUri = try c.decodeIfPresent(String.self, forKey: .returnPhotoUri) ?? ""
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        createdAt = try c.decodeIfPresent(Int64.self, forKey: .createdAt) ?? now
        updatedAt = try c.decodeIfPresent(Int64.self, forKey: .updatedAt) ?? now
    }
}

extension ReviewItem: Decodable {
    private enum CodingKeys: String, CodingKey {
        case id, authorName, petInfo, rating, serviceType, content, dateText, photoDataUri
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(String.self, forKey: .id) ?? UUID().uuidString
        authorName = try c.decodeIfPresent(String.self, forKey: .authorName) ?? "보호자님"
        petInfo = try c.decodeIfPresent(String.self, forKey: .petInfo) ?? ""
        rating = try c.decodeIfPresent(Int.self, forKey: .rating) ?? 5
        serviceType = try c.decodeIfPresent(String.self, forKey: .serviceType) ?? "병원 진료 동행"
        content = try c.decodeIfPresent(String.self, forKey: .content) ?? ""
        dateText = try c.decodeIfPresent(String.self, forKey: .dateText) ?? ""
        photoDataUri = try c.decodeIfPresent(String.self, forKey: .photoDataUri) ?? ""
    }
}

extension GuardianProfile: Decodable {
    private enum CodingKeys: String, CodingKey {
        case userId, userEmail, provider, ownerName, ownerPhone, pickupAddress, detailAddress
        case points, referralCode, pushEnabled, isLargeFontMode, lastRouletteDate
        case referralRedeemed, storeReviewClaimed, isIdentityVerified
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        userId = try c.decodeIfPresent(String.self, forKey: .userId) ?? ""
        userEmail = try c.decodeIfPresent(String.self, forKey: .userEmail) ?? ""
        provider = try c.decodeIfPresent(String.self, forKey: .provider) ?? "iOS"
        ownerName = try c.decodeIfPresent(String.self, forKey: .ownerName) ?? ""
        ownerPhone = try c.decodeIfPresent(String.self, forKey: .ownerPhone) ?? ""
        pickupAddress = try c.decodeIfPresent(String.self, forKey: .pickupAddress) ?? ""
        detailAddress = try c.decodeIfPresent(String.self, forKey: .detailAddress) ?? ""
        points = try c.decodeIfPresent(Int.self, forKey: .points) ?? 1000
        referralCode = try c.decodeIfPresent(String.self, forKey: .referralCode) ?? ""
        pushEnabled = try c.decodeIfPresent(Bool.self, forKey: .pushEnabled) ?? true
        isLargeFontMode = try c.decodeIfPresent(Bool.self, forKey: .isLargeFontMode) ?? false
        lastRouletteDate = try c.decodeIfPresent(String.self, forKey: .lastRouletteDate) ?? ""
        referralRedeemed = try c.decodeIfPresent(Bool.self, forKey: .referralRedeemed) ?? false
        storeReviewClaimed = try c.decodeIfPresent(Bool.self, forKey: .storeReviewClaimed) ?? false
        isIdentityVerified = try c.decodeIfPresent(Bool.self, forKey: .isIdentityVerified) ?? false
    }
}
