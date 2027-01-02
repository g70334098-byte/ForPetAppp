import Foundation
import Combine
import SwiftUI
import CoreLocation
import UserNotifications
#if canImport(KakaoSDKUser)
import KakaoSDKUser
#endif
#if canImport(GoogleSignIn)
import GoogleSignIn
#endif

struct SocialAuthPrefill {
    let provider: String // "Apple" or "Kakao"
    let userId: String
    let email: String
    let ownerName: String
}

struct ForceUpdateInfo: Equatable {
    let minVersionCode: Int
    let latestVersionName: String
    let updateMessage: String
    let storeUrl: String
}

final class BaldongAppStore: NSObject, ObservableObject, CLLocationManagerDelegate {
    // MARK: - 화면 라우팅 & 권한
    @Published var currentScreen: ScreenState = .onboarding
    @Published var isGuestMode: Bool = false
    @Published var isAdminUser: Bool = false
    @Published var currentAdminName: String = "최지훈 대표님"
    @Published var loggedGuardProfile: GuardAccountProfile? = nil
    @Published var guardIsOnDuty: Bool = true
    @Published var guardServiceDistricts: [String] = ["부산 전체"]

    // MARK: - 메인 4개 탭 상태 (홈 / 예약 / 내 반려동물 / 마이페이지)
    @Published var selectedTab: MainTab = .home
    @Published var isLargeFontMode: Bool = false
    @Published var locationStatusText: String = "📍 부산광역시 실시간 케어 권역"
    @Published var currentUserLat: Double = 35.1576
    @Published var currentUserLng: Double = 129.0591
    @Published var hasRealUserGps: Bool = false

    // MARK: - 데이터 저장소
    @Published var hospitals: [HospitalInfo] = [] {
        didSet { rebuildHospitalCaches() }
    }
    @Published var orders: [BookingItem] = [] {
        didSet { rebuildOrderCaches() }
    }
    @Published var profile: GuardianProfile = GuardianProfile() {
        didSet { rebuildOrderCaches() }
    }
    @Published var pets: [PetProfile] = []
    @Published var activePetId: String = ""
    @Published var reviews: [ReviewItem] = []
    @Published var pointLogs: [PointLog] = []
    @Published var medications: [MedicationItem] = []
    @Published var vaccines: [VaccineScheduleItem] = []
    @Published var expenses: [PetExpenseItem] = []
    @Published var coupons: [CouponItem] = []
    @Published var favoriteHospitals: [String] = []
    @Published var favoriteAddresses: [String] = []
    @Published var lastBookedHospitalName: String = ""

    // MARK: - 공용 시트 / 프리필 상태
    @Published var isBookingSheetPresented: Bool = false
    @Published var selectedHospitalForBooking: HospitalInfo? = nil
    @Published var selectedTrimForBooking: ServiceTrim = .reserved
    @Published var quickBookingPrefill: QuickBookingPrefill? = nil
    @Published var pendingSocialSignUp: SocialAuthPrefill? = nil
    @Published var selectedDistrictFilter: String = "전체"
    @Published var isCloudConnected: Bool = false {
        didSet { rebuildOrderCaches() }
    }
    @Published var cloudStatusText: String = ""
    @Published var toastMessage: String? = nil
    @Published var forceUpdateInfo: ForceUpdateInfo? = nil

    // MARK: - Admin 실시간 모니터링
    @Published var liveGuards: [GuardLiveLocation] = []
    @Published var sosAlerts: [GuardSosAlertItem] = []
    @Published var adminMembers: [AdminCloudUser] = []
    @Published var adminMembersSyncError: String? = nil
    @Published var settlementRequests: [GuardSettlementRequestItem] = []

    private let locationManager = CLLocationManager()
    private let geocoder = CLGeocoder()
    private let persistenceQueue = DispatchQueue(label: "com.baldong.store.persistence", qos: .utility)
    private var ordersSaveWorkItem: DispatchWorkItem?
    private var lastRealtimeFetchAt: Date = .distantPast
    private var lastGuardAccountsFetchAt: Date = .distantPast

    // MARK: - O(1) 조회용 메모리 캐시 (렌더링 중 반복 필터/스캔 제거)
    private var cachedMyOrders: [BookingItem] = []
    private var cachedActiveOrder: BookingItem? = nil
    private var cachedActiveOrderCount: Int = 0
    private var cachedDistricts: [String] = ["전체"]
    private var hospitalByExactName: [String: HospitalInfo] = [:]

    // Persistence Keys
    private let kOnboarded = "baldong_ios_is_onboarded_v2"
    private let kTermsAgreed = "baldong_ios_is_terms_agreed_v2"
    private let kLoggedIn = "baldong_ios_is_logged_in_v2"
    private let kOrders = "baldong_ios_orders_v2"
    private let kProfile = "baldong_ios_profile_v2"
    private let kPets = "baldong_ios_pets_v2"
    private let kActivePetId = "baldong_ios_active_pet_id_v2"
    private let kReviews = "baldong_ios_reviews_v2"
    private let kPointLogs = "baldong_ios_point_logs_v2"
    private let kMedications = "baldong_ios_meds_v2"
    private let kVaccines = "baldong_ios_vaccines_v2"
    private let kExpenses = "baldong_ios_expenses_v2"
    private let kCoupons = "baldong_ios_coupons_v2"
    private let kFavoriteHospitals = "baldong_ios_fav_hospitals_v2"
    private let kFavoriteAddresses = "baldong_ios_fav_addresses_v2"
    private let kLastBookedHospital = "baldong_ios_last_booked_hospital_v1"
    private let kStagePushDedupePrefix = "baldong_ios_stage_push_"
    private let kLocalProfileTs = "baldong_ios_profile_ts_v2"
    private let kLocalPointsTs = "baldong_ios_points_ts_v2"
    private let kLocalExtTsPrefix = "baldong_ios_ext_ts_"

    private var resolvedUserDocId: String {
        let uid = profile.userId.trimmingCharacters(in: .whitespacesAndNewlines)
        if !uid.isEmpty { return uid }
        let email = profile.userEmail.trimmingCharacters(in: .whitespacesAndNewlines)
        if !email.isEmpty { return email }
        return profile.ownerPhone.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    private func localTimestamp(for key: String) -> Int64 {
        Int64(UserDefaults.standard.double(forKey: key))
    }

    private func setLocalTimestamp(_ ts: Int64, for key: String) {
        UserDefaults.standard.set(Double(ts), forKey: key)
    }

    private func nowMillis() -> Int64 {
        Int64(Date().timeIntervalSince1970 * 1000)
    }

    override init() {
        super.init()
        FirebaseSyncService.shared.configureIfAvailable()
        hospitals = HospitalRepository.loadBundledHospitals()
        rebuildHospitalCaches()
        loadLocalState()
        ensureDefaults()
        refreshCloudState()
        rebuildOrderCaches()
        startCloudListeners()
        startAppVersionListener()
        resolveInitialScreen()
        setupLocation()
        syncCareReminders()
    }

    private func startAppVersionListener() {
        let currentBuild = Int((Bundle.main.infoDictionary?["CFBundleVersion"] as? String) ?? "") ?? 314
        FirebaseSyncService.shared.listenAppVersionConfig { [weak self] minCode, latestName, message, storeUrl in
            guard let self = self else { return }
            if currentBuild < minCode {
                self.forceUpdateInfo = ForceUpdateInfo(
                    minVersionCode: minCode,
                    latestVersionName: latestName,
                    updateMessage: message,
                    storeUrl: storeUrl
                )
            } else {
                self.forceUpdateInfo = nil
            }
        }
    }

    private func rebuildHospitalCaches() {
        var lookup: [String: HospitalInfo] = Dictionary(minimumCapacity: hospitals.count)
        var districtSet = Set<String>()
        for h in hospitals {
            if lookup[h.name] == nil {
                lookup[h.name] = h
            }
            districtSet.insert(h.region)
        }
        hospitalByExactName = lookup
        cachedDistricts = ["전체"] + districtSet.sorted()
    }

    private func rebuildOrderCaches() {
        let uid = profile.userId.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let email = profile.userEmail.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let phoneDigits = profile.ownerPhone.filter { $0.isNumber }
        let hasIdentity = !uid.isEmpty || !email.isEmpty || phoneDigits.count >= 8

        var mine: [BookingItem] = []
        mine.reserveCapacity(orders.count)
        var firstActive: BookingItem? = nil
        var activeCount = 0

        for item in orders {
            // 식별자(uid/email/phone)가 모두 비어 있는 경우 오프라인 로컬 미귀속 건만 표시하고, 클라우드 타 회원 주문 노출을 원천 차단
            let owned: Bool
            if !hasIdentity {
                owned = !isCloudConnected && item.userId.isEmpty && item.userEmail.isEmpty
            } else {
                owned = matchesOrderOwner(item, uid: uid, email: email, phoneDigits: phoneDigits)
            }
            if owned {
                mine.append(item)
                if !item.isCompleted && !item.isCancelled {
                    activeCount += 1
                    if firstActive == nil {
                        firstActive = item
                    }
                }
            }
        }
        cachedMyOrders = mine
        cachedActiveOrder = firstActive
        cachedActiveOrderCount = activeCount
    }

    private func matchesOrderOwner(_ item: BookingItem, uid: String, email: String, phoneDigits: String) -> Bool {
        let oUid = item.userId.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let oEmail = item.userEmail.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if !uid.isEmpty && !oUid.isEmpty && oUid == uid { return true }
        if !email.isEmpty && ((!oEmail.isEmpty && oEmail == email) || (!oUid.isEmpty && oUid == email)) { return true }
        if !uid.isEmpty && !oEmail.isEmpty && oEmail == uid { return true }
        if phoneDigits.count >= 8 && item.ownerPhone.filter({ $0.isNumber }) == phoneDigits { return true }
        if !isCloudConnected && oUid.isEmpty && oEmail.isEmpty { return true }
        return false
    }

    // MARK: - Computed Helpers
    static let guestDemoPets: [PetProfile] = [
        PetProfile(id: "demo_1", species: "강아지", name: "초코", ownerRealName: "", type: "토이푸들", gender: "남아", neutered: true, weight: "4.2", hospital: "명지24시온누리메디컬센터", symptoms: "슬개골 탈구 2기, 관절 주의"),
        PetProfile(id: "demo_2", species: "강아지", name: "보리", ownerRealName: "", type: "말티즈", gender: "여아", neutered: true, weight: "3.1", hospital: "24시센텀동물메디컬센터", symptoms: "소화기 민감, 정기 스케일링 필요"),
        PetProfile(id: "demo_3", species: "고양이", name: "나비", ownerRealName: "", type: "코리안숏헤어", gender: "남아", neutered: true, weight: "4.8", hospital: "24시부산동물의료원", symptoms: "이동 스트레스 민감, 펠리웨이 안심 케어")
    ]

    /// 게스트 둘러보기 모드에서만 체험 예시 반려동물 표시 · 로그인 회원은 본인 등록 반려동물만 표시
    var displayedPets: [PetProfile] {
        if !pets.isEmpty { return pets }
        if isGuestMode { return Self.guestDemoPets }
        return []
    }

    var isShowingDemoPets: Bool {
        isGuestMode && pets.isEmpty
    }

    var activePet: PetProfile {
        let source = displayedPets
        if let found = source.first(where: { $0.id == activePetId }) {
            return found
        }
        return source.first ?? PetProfile(
            id: "",
            species: "강아지",
            name: "",
            ownerRealName: profile.ownerName,
            type: "",
            gender: "남아",
            neutered: true,
            weight: "4.5",
            hospital: "",
            symptoms: ""
        )
    }

    /// 주문이 현재 로그인한 보호자 본인의 것인지 판별 (myOrders / cancelOrder 공통 기준)
    func isOrderOwnedByCurrentUser(_ item: BookingItem) -> Bool {
        let uid = profile.userId.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let email = profile.userEmail.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let phoneDigits = profile.ownerPhone.filter { $0.isNumber }
        if uid.isEmpty && email.isEmpty && phoneDigits.count < 8 {
            return !isCloudConnected && item.userId.isEmpty && item.userEmail.isEmpty
        }
        return matchesOrderOwner(item, uid: uid, email: email, phoneDigits: phoneDigits)
    }

    /// 현재 로그인한 보호자 본인의 예약만 안전하게 필터링 (타 회원 개인정보/예약 노출 차단)
    var myOrders: [BookingItem] {
        cachedMyOrders
    }

    func liveOrder(for id: String) -> BookingItem? {
        orders.first(where: { $0.id == id })
    }

    var activeOrder: BookingItem? {
        cachedActiveOrder
    }

    var activeOrderCount: Int {
        cachedActiveOrderCount
    }

    var allDistricts: [String] {
        cachedDistricts
    }

    var accountDisplayLabel: String {
        if !profile.userEmail.isEmpty { return profile.userEmail }
        if !profile.userId.isEmpty { return profile.userId }
        return profile.ownerName.isEmpty ? "발자국동행보호자" : profile.ownerName
    }

    func findHospital(named name: String) -> HospitalInfo? {
        let clean = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { return nil }
        if let exact = hospitalByExactName[clean] { return exact }
        return hospitals.first(where: { $0.name.localizedCaseInsensitiveContains(clean) || clean.localizedCaseInsensitiveContains($0.name) })
    }

    // MARK: - Toast Notification
    func showToast(_ message: String) {
        DispatchQueue.main.async {
            self.toastMessage = message
            DispatchQueue.main.asyncAfter(deadline: .now() + 2.6) {
                if self.toastMessage == message {
                    self.toastMessage = nil
                }
            }
        }
    }

    // MARK: - Screen Routing
    private func resolveInitialScreen() {
        let onboarded = UserDefaults.standard.bool(forKey: kOnboarded)
        let loggedIn = UserDefaults.standard.bool(forKey: kLoggedIn)

        // 약관 동의는 회원가입 화면에서 1회만 진행 (중복 동의 제거)
        if !onboarded {
            currentScreen = .onboarding
        } else if loggedIn {
            currentScreen = .main
        } else {
            currentScreen = .login
        }
    }

    func completeOnboarding() {
        UserDefaults.standard.set(true, forKey: kOnboarded)
        UserDefaults.standard.set(true, forKey: kTermsAgreed)
        currentScreen = .login
    }

    func completeTermsAgreement() {
        UserDefaults.standard.set(true, forKey: kTermsAgreed)
        currentScreen = .login
    }

    func enterGuestMode() {
        isGuestMode = true
        isAdminUser = false
        if pets.isEmpty && (activePetId.isEmpty || !Self.guestDemoPets.contains(where: { $0.id == activePetId })) {
            activePetId = Self.guestDemoPets.first?.id ?? ""
        }
        selectedTab = .home
        currentScreen = .main
    }

    func requireLoginForAction(_ message: String = "예약 진행을 위해 1초 간편 로그인을 진행해 주세요.") {
        isGuestMode = false
        currentScreen = .login
        showToast(message)
    }

    func completeMemberLogin(
        userId: String,
        email: String,
        ownerName: String,
        phone: String,
        address: String,
        detailAddress: String,
        provider: String,
        points: Int? = nil,
        lastRouletteDate: String? = nil,
        referralRedeemed: Bool? = nil,
        storeReviewClaimed: Bool? = nil
    ) {
        let previousUserId = profile.userId.trimmingCharacters(in: .whitespacesAndNewlines)
        let incomingUserId = userId.trimmingCharacters(in: .whitespacesAndNewlines)
        if !previousUserId.isEmpty && previousUserId.caseInsensitiveCompare(incomingUserId) != .orderedSame {
            // 다른 계정으로 전환 시 이전 계정의 로컬 개인정보·반려동물·포인트 내역이 새 계정에 혼입되지 않도록 완전 초기화
            profile = GuardianProfile()
            pets = []
            pointLogs = []
            medications = []
            vaccines = []
            expenses = []
            coupons = []
            favoriteHospitals = []
            favoriteAddresses = []
            resetSyncTimestamps()
            ensureDefaults()
            saveAllLocal()
        }

        profile.userId = incomingUserId
        profile.userEmail = email
        if !ownerName.isEmpty { profile.ownerName = ownerName }
        if !phone.isEmpty { profile.ownerPhone = phone }
        if !address.isEmpty { profile.pickupAddress = address }
        if !detailAddress.isEmpty { profile.detailAddress = detailAddress }
        profile.provider = provider
        if let p = points { profile.points = p }
        if let roulette = lastRouletteDate, !roulette.isEmpty { profile.lastRouletteDate = roulette }
        if let redeemed = referralRedeemed, redeemed { profile.referralRedeemed = true }
        if let reviewed = storeReviewClaimed, reviewed { profile.storeReviewClaimed = true }
        if profile.referralCode.isEmpty {
            profile.referralCode = generateReferralCode(seed: incomingUserId)
        }
        let hasIncomingAddress = !address.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ||
            !detailAddress.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
        saveProfile(syncCloud: true, syncPoints: points != nil, syncAddressFields: hasIncomingAddress)
        UserDefaults.standard.set(true, forKey: kLoggedIn)
        isGuestMode = false
        isAdminUser = false
        if activePetId.hasPrefix("demo_") {
            activePetId = pets.first?.id ?? ""
            UserDefaults.standard.set(activePetId, forKey: kActivePetId)
        }
        selectedTab = .home
        startCloudListeners(forceReattach: true)
        FirebaseSyncService.shared.subscribeToGuardTopic(false)
        FirebaseSyncService.shared.syncCurrentIosFcmToken(userId: resolvedUserDocId, guardSlot: nil)
        currentScreen = .main
    }

    func completeGuardLogin(guardProfile: GuardAccountProfile) {
        loggedGuardProfile = guardProfile
        guardIsOnDuty = guardProfile.isOnDuty
        guardServiceDistricts = guardProfile.serviceDistricts.isEmpty ? ["부산 전체"] : guardProfile.serviceDistricts
        isAdminUser = false
        startCloudListeners()
        let slot = GuardSlot(rawValue: guardProfile.id.lowercased()) ?? .guard1
        FirebaseSyncService.shared.subscribeToGuardTopic(true)
        FirebaseSyncService.shared.syncCurrentIosFcmToken(userId: nil, guardSlot: slot, guardDocId: guardProfile.id)
        currentScreen = .driver
    }

    func completeAdminLogin(adminName: String) {
        isAdminUser = true
        currentAdminName = adminName
        adminMembersSyncError = nil
        startCloudListeners()
        FirebaseSyncService.shared.listenToCloudUsersDetailed(
            onUpdate: { [weak self] users in
                DispatchQueue.main.async {
                    guard let self = self else { return }
                    self.adminMembersSyncError = nil
                    if self.adminMembers != users {
                        self.adminMembers = users
                    }
                }
            },
            onError: { [weak self] errMsg in
                DispatchQueue.main.async {
                    self?.adminMembersSyncError = "회원 DB 동기화 오류: \(errMsg) (관리자 재로그인 후 다시 시도해 주세요)"
                }
            }
        )
        FirebaseSyncService.shared.listenToAllLiveGuards { [weak self] guards in
            DispatchQueue.main.async {
                guard let self = self, self.liveGuards != guards else { return }
                self.liveGuards = guards
            }
        }
        FirebaseSyncService.shared.listenToSosAlerts { [weak self] alerts in
            DispatchQueue.main.async {
                guard let self = self, self.sosAlerts != alerts else { return }
                self.sosAlerts = alerts
            }
        }
        FirebaseSyncService.shared.listenToAllSettlementRequests { [weak self] reqs in
            DispatchQueue.main.async {
                guard let self = self, self.settlementRequests != reqs else { return }
                self.settlementRequests = reqs
            }
        }
        currentScreen = .admin
    }

    func logout() {
        isGuestMode = false
        UserDefaults.standard.set(false, forKey: kLoggedIn)
        ordersSaveWorkItem?.cancel()
        ordersSaveWorkItem = nil
        isAdminUser = false
        loggedGuardProfile = nil
        pendingSocialSignUp = nil
        profile = GuardianProfile()
        pets = []
        activePetId = ""
        pointLogs = []
        medications = []
        vaccines = []
        expenses = []
        coupons = []
        favoriteHospitals = []
        favoriteAddresses = []
        orders = []
        lastBookedHospitalName = ""
        resetSyncTimestamps()
        UserDefaults.standard.removeObject(forKey: kLastBookedHospital)
        persistenceQueue.async { [kOrders] in
            UserDefaults.standard.removeObject(forKey: kOrders)
        }
        saveAllLocal()
        liveGuards = []
        sosAlerts = []
        adminMembers = []
        adminMembersSyncError = nil
        settlementRequests = []
        selectedTab = .home
        FirebaseSyncService.shared.subscribeToGuardTopic(false)
        FirebaseSyncService.shared.detachAllListeners()
        FirebaseSyncService.shared.signOutAuth()
        #if canImport(KakaoSDKUser)
        UserApi.shared.logout { _ in }
        #endif
        #if canImport(GoogleSignIn)
        GIDSignIn.sharedInstance.signOut()
        #endif
        currentScreen = .login
    }

    func deleteAccountAndReset() {
        let uid = profile.userId.trimmingCharacters(in: .whitespacesAndNewlines)
        let email = profile.userEmail.trimmingCharacters(in: .whitespacesAndNewlines)
        let phone = profile.ownerPhone.trimmingCharacters(in: .whitespacesAndNewlines)
        let finalizeLocalReset: (Bool) -> Void = { [weak self] cloudDeleted in
            DispatchQueue.main.async {
                guard let self = self else { return }
                self.profile = GuardianProfile()
                self.pets = []
                self.orders = []
                self.pointLogs = []
                self.medications = []
                self.vaccines = []
                self.expenses = []
                self.favoriteHospitals = []
                self.favoriteAddresses = []
                self.resetSyncTimestamps()
                self.ensureDefaults()
                self.saveAllLocal()
                self.logout()
                self.showToast(
                    cloudDeleted
                        ? "회원 탈퇴 및 로컬/클라우드 계정 정보·주문 개인정보가 완전히 파기되었습니다."
                        : "로컬 계정 정보가 초기화되었습니다. (클라우드 삭제는 네트워크 확인 후 재시도해 주세요.)"
                )
            }
        }
        // 반드시 인증 세션이 살아있는 상태에서 Firestore 계정 삭제 + orders PII 파기 완료 후 로그아웃 진행
        FirebaseSyncService.shared.deleteUserAccount(userId: uid, email: email, phone: phone) { deleted in
            finalizeLocalReset(deleted)
        }
    }

    func markOrdersSettledLocally(_ orderIds: [String]) {
        let idSet = Set(orderIds)
        guard !idSet.isEmpty else { return }
        var changed = false
        for i in orders.indices where idSet.contains(orders[i].id) {
            if !orders[i].isSettled {
                orders[i].isSettled = true
                changed = true
            }
        }
        if changed {
            saveLocalOrders()
        }
    }

    // MARK: - Cloud Listeners
    func refreshCloudState() {
        isCloudConnected = FirebaseSyncService.shared.isConfigured
        cloudStatusText = FirebaseSyncService.shared.statusDescription
    }

    func startCloudListeners(forceReattach: Bool = false) {
        if forceReattach || !FirebaseSyncService.shared.hasActiveOrdersListener {
            FirebaseSyncService.shared.listenToOrders { [weak self] cloudOrders in
                DispatchQueue.main.async {
                    guard let self = self else { return }
                    guard self.orders != cloudOrders else { return }
                    let previousOrders = self.orders
                    self.orders = cloudOrders
                    self.saveLocalOrders()
                    self.dispatchFiveStageNotificationsIfNeeded(previous: previousOrders, updated: cloudOrders)
                }
            }
        }
        if !isAdminUser && loggedGuardProfile == nil && UserDefaults.standard.bool(forKey: kLoggedIn) {
            let docId = resolvedUserDocId
            if !docId.isEmpty && (forceReattach || !FirebaseSyncService.shared.hasActiveMyUserProfileListener(for: docId)) {
                FirebaseSyncService.shared.listenToMyUserProfile(userId: docId) { [weak self] data in
                    DispatchQueue.main.async {
                        self?.applyCloudUserSnapshot(data)
                    }
                }
            }
        }
        let now = Date()
        if forceReattach || now.timeIntervalSince(lastGuardAccountsFetchAt) > 60 {
            lastGuardAccountsFetchAt = now
            FirebaseSyncService.shared.fetchGuardAccountsOnce {}
        }
    }

    private func resetSyncTimestamps() {
        let defaults = UserDefaults.standard
        defaults.removeObject(forKey: kLocalProfileTs)
        defaults.removeObject(forKey: kLocalPointsTs)
        let extKeys = [
            "multi_pet_list_json", "point_logs_json", "medication_list_json",
            "vaccine_list_json", "pet_expense_list_json", "coupon_list_json",
            "favorite_hospitals_json", "favorite_addresses_json", "reviews_json"
        ]
        for key in extKeys {
            defaults.removeObject(forKey: kLocalExtTsPrefix + key)
        }
    }

    /// Firestore users/{userId} 실시간 스냅샷을 로컬에 안전하게 병합 (관리자 홈페이지 수정분·안드로이드 연동·재설치 복원)
    private func applyCloudUserSnapshot(_ d: [String: Any]) {
        let cloudUpdatedAt = Self.parseCloudInt64(d["updatedAt"])
        let localProfileTs = localTimestamp(for: kLocalProfileTs)
        let isCloudProfileNewer = localProfileTs == 0 || cloudUpdatedAt > localProfileTs

        var profileChanged = false
        var updatedProfile = profile

        if updatedProfile.ownerName.trimmingCharacters(in: .whitespacesAndNewlines) == "홍길동" {
            updatedProfile.ownerName = ""
            profileChanged = true
        }
        let cloudName = ((d["ownerRealName"] as? String) ?? (d["name"] as? String) ?? "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        if !cloudName.isEmpty && cloudName != "홍길동" && (updatedProfile.ownerName.isEmpty || (isCloudProfileNewer && updatedProfile.ownerName != cloudName)) {
            updatedProfile.ownerName = cloudName
            profileChanged = true
        }

        let cloudPhone = ((d["phone"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        if !cloudPhone.isEmpty && (updatedProfile.ownerPhone.isEmpty || (isCloudProfileNewer && updatedProfile.ownerPhone != cloudPhone)) {
            updatedProfile.ownerPhone = cloudPhone
            profileChanged = true
        }

        let cloudEmail = ((d["email"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        if !cloudEmail.isEmpty && updatedProfile.userEmail.isEmpty {
            updatedProfile.userEmail = cloudEmail
            profileChanged = true
        }

        let cloudRoad = ((d["address"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let cloudDetail = ((d["detailAddress"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let cloudFull = ((d["fullAddress"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let resolvedCloudRoad = !cloudRoad.isEmpty ? cloudRoad : cloudFull

        if !resolvedCloudRoad.isEmpty && (updatedProfile.pickupAddress.isEmpty || (isCloudProfileNewer && updatedProfile.pickupAddress != resolvedCloudRoad)) {
            updatedProfile.pickupAddress = resolvedCloudRoad
            profileChanged = true
        }
        if (!cloudDetail.isEmpty && updatedProfile.detailAddress.isEmpty) || (isCloudProfileNewer && !resolvedCloudRoad.isEmpty && updatedProfile.detailAddress != cloudDetail) {
            updatedProfile.detailAddress = cloudDetail
            profileChanged = true
        }

        let cloudRef = ((d["referralCode"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        if !cloudRef.isEmpty && updatedProfile.referralCode.isEmpty {
            updatedProfile.referralCode = cloudRef
            profileChanged = true
        }
        if let roulette = d["lastRouletteDate"] as? String, !roulette.isEmpty, updatedProfile.lastRouletteDate != roulette, isCloudProfileNewer {
            updatedProfile.lastRouletteDate = roulette
            profileChanged = true
        }
        if (d["referralRedeemed"] as? Bool) == true && !updatedProfile.referralRedeemed {
            updatedProfile.referralRedeemed = true
            profileChanged = true
        }
        if (d["storeReviewClaimed"] as? Bool) == true && !updatedProfile.storeReviewClaimed {
            updatedProfile.storeReviewClaimed = true
            profileChanged = true
        }

        // 포인트 동기화 (관리자 홈페이지 지급/차감 즉시 반영)
        if let rawPts = d["points"] {
            let cloudPts = max(0, Self.parseCloudInt(rawPts))
            let cloudPtsTs = Self.parseCloudInt64(d["points_ts"])
            let effectivePtsTs = cloudPtsTs > 0 ? cloudPtsTs : cloudUpdatedAt
            let localPtsTs = localTimestamp(for: kLocalPointsTs)
            if (localPtsTs == 0 || effectivePtsTs > localPtsTs) && updatedProfile.points != cloudPts {
                updatedProfile.points = cloudPts
                if effectivePtsTs > 0 { setLocalTimestamp(effectivePtsTs, for: kLocalPointsTs) }
                profileChanged = true
            }
        }

        if profileChanged {
            profile = updatedProfile
            if cloudUpdatedAt > localProfileTs {
                setLocalTimestamp(cloudUpdatedAt, for: kLocalProfileTs)
            }
            writeLocalProfileSync(updatedProfile)
        }

        // 확장 JSON 데이터 복원 (반려동물 / 포인트 내역 / 복약 / 접종 / 가계부 / 즐겨찾기 / 후기)
        restoreExtendedArray(d, key: "point_logs_json", as: [PointLog].self) { restored in
            if !restored.isEmpty && self.pointLogs != restored {
                self.pointLogs = restored
                self.writeLocalDataSync(restored, forKey: self.kPointLogs)
            }
        }
        restoreExtendedArray(d, key: "multi_pet_list_json", as: [PetProfile].self) { restored in
            guard !restored.isEmpty else { return }
            // 클라우드 백업 시 용량 초과로 제외된 사진이 있다면 로컬 사진 보존
            let localPhotos = Dictionary(uniqueKeysWithValues: self.pets.map { ($0.id, $0.photoDataUri) })
            let merged = restored.map { pet -> PetProfile in
                var copy = pet
                if copy.photoDataUri.isEmpty, let localPhoto = localPhotos[copy.id], !localPhoto.isEmpty {
                    copy.photoDataUri = localPhoto
                }
                return copy
            }
            if self.pets != merged {
                self.pets = merged
                if let cloudActiveId = d["active_pet_id"] as? String, !cloudActiveId.isEmpty,
                   merged.contains(where: { $0.id == cloudActiveId }) {
                    self.activePetId = cloudActiveId
                } else if !merged.contains(where: { $0.id == self.activePetId }) {
                    self.activePetId = merged.first?.id ?? ""
                }
                self.writeLocalDataSync(self.pets, forKey: self.kPets)
                UserDefaults.standard.set(self.activePetId, forKey: self.kActivePetId)
            }
        }
        restoreExtendedArray(d, key: "medication_list_json", as: [MedicationItem].self) { restored in
            if self.medications != restored {
                self.medications = restored
                self.writeLocalDataSync(restored, forKey: self.kMedications)
                self.syncCareReminders()
            }
        }
        restoreExtendedArray(d, key: "vaccine_list_json", as: [VaccineScheduleItem].self) { restored in
            if !restored.isEmpty && self.vaccines != restored {
                self.vaccines = restored
                self.writeLocalDataSync(restored, forKey: self.kVaccines)
                self.syncCareReminders()
            }
        }
        restoreExtendedArray(d, key: "pet_expense_list_json", as: [PetExpenseItem].self) { restored in
            if self.expenses != restored {
                self.expenses = restored
                self.writeLocalDataSync(restored, forKey: self.kExpenses)
            }
        }
        restoreExtendedArray(d, key: "coupon_list_json", as: [CouponItem].self) { restored in
            if !restored.isEmpty && self.coupons != restored {
                self.coupons = restored
                self.writeLocalDataSync(restored, forKey: self.kCoupons)
            }
        }
        restoreExtendedArray(d, key: "favorite_hospitals_json", as: [String].self) { restored in
            if self.favoriteHospitals != restored {
                self.favoriteHospitals = restored
                UserDefaults.standard.set(restored, forKey: self.kFavoriteHospitals)
            }
        }
        restoreExtendedArray(d, key: "favorite_addresses_json", as: [String].self) { restored in
            if self.favoriteAddresses != restored {
                self.favoriteAddresses = restored
                UserDefaults.standard.set(restored, forKey: self.kFavoriteAddresses)
            }
        }
        restoreExtendedArray(d, key: "reviews_json", as: [ReviewItem].self) { restored in
            let cleaned = self.stripLegacySeededReviews(restored)
            if !cleaned.isEmpty && self.reviews != cleaned {
                self.reviews = cleaned
                self.writeLocalDataSync(cleaned, forKey: self.kReviews)
            }
        }
    }

    private func restoreExtendedArray<T: Decodable>(
        _ d: [String: Any],
        key: String,
        as type: T.Type,
        apply: (T) -> Void
    ) {
        guard let jsonStr = d[key] as? String, !jsonStr.isEmpty,
              let jsonData = jsonStr.data(using: .utf8) else { return }
        let cloudTs = Self.parseCloudInt64(d["\(key)_ts"])
        let localTs = localTimestamp(for: kLocalExtTsPrefix + key)
        guard localTs == 0 || cloudTs > localTs else { return }
        if let decoded = try? JSONDecoder().decode(type, from: jsonData) {
            apply(decoded)
            if cloudTs > 0 {
                setLocalTimestamp(cloudTs, for: kLocalExtTsPrefix + key)
            }
        }
    }

    private static func parseCloudInt(_ raw: Any) -> Int {
        if let v = raw as? Int { return v }
        if let v = raw as? Int64 { return Int(v) }
        if let v = raw as? Double { return Int(v) }
        if let v = raw as? NSNumber { return v.intValue }
        if let s = raw as? String, let parsed = Int(s.trimmingCharacters(in: .whitespacesAndNewlines)) { return parsed }
        return 0
    }

    private static func parseCloudInt64(_ raw: Any?) -> Int64 {
        if let v = raw as? Int64 { return v }
        if let v = raw as? Int { return Int64(v) }
        if let v = raw as? Double { return Int64(v) }
        if let v = raw as? NSNumber { return v.int64Value }
        if let s = raw as? String, let parsed = Int64(s.trimmingCharacters(in: .whitespacesAndNewlines)) { return parsed }
        return 0
    }

    /// 포그라운드 복귀·가드/관리자 화면 진입·수동 새로고침 시 서버 최신 오더 동기화
    func refreshRealtimeOrders(
        forceServerFetch: Bool = true,
        reattachListener: Bool = true,
        completion: (() -> Void)? = nil
    ) {
        guard FirebaseSyncService.shared.isConfigured else {
            DispatchQueue.main.async { completion?() }
            return
        }
        let now = Date()
        if !reattachListener && FirebaseSyncService.shared.hasActiveOrdersListener && now.timeIntervalSince(lastRealtimeFetchAt) < 5.0 {
            DispatchQueue.main.async { completion?() }
            return
        }
        lastRealtimeFetchAt = now
        if forceServerFetch {
            FirebaseSyncService.shared.fetchOrdersOnce { [weak self] freshOrders in
                DispatchQueue.main.async {
                    if let self = self, let freshOrders = freshOrders, self.orders != freshOrders {
                        self.orders = freshOrders
                        self.saveLocalOrders()
                    }
                    completion?()
                }
            }
        } else {
            DispatchQueue.main.async { completion?() }
        }
        startCloudListeners(forceReattach: reattachListener)
    }

    // MARK: - Location (TopBar GPS)
    private func setupLocation() {
        locationManager.delegate = self
        locationManager.desiredAccuracy = kCLLocationAccuracyHundredMeters
        if locationManager.authorizationStatus == .notDetermined {
            locationManager.requestWhenInUseAuthorization()
        } else if locationManager.authorizationStatus == .authorizedWhenInUse || locationManager.authorizationStatus == .authorizedAlways {
            locationManager.requestLocation()
        }
    }

    func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        if manager.authorizationStatus == .authorizedWhenInUse || manager.authorizationStatus == .authorizedAlways {
            manager.requestLocation()
        }
    }

    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let loc = locations.last else { return }
        DispatchQueue.main.async {
            self.currentUserLat = loc.coordinate.latitude
            self.currentUserLng = loc.coordinate.longitude
            self.hasRealUserGps = true
        }
        geocoder.reverseGeocodeLocation(loc, preferredLocale: Locale(identifier: "ko_KR")) { [weak self] placemarks, _ in
            guard let self = self, let pm = placemarks?.first else { return }
            let area = [pm.administrativeArea, pm.locality, pm.subLocality]
                .compactMap { $0 }
                .reduce(into: [String]()) { acc, part in
                    if !acc.contains(part) { acc.append(part) }
                }
                .joined(separator: " ")
            if !area.isEmpty {
                DispatchQueue.main.async {
                    self.locationStatusText = "📍 현재 위치: \(area)"
                }
            }
        }
    }

    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {}

    // MARK: - Booking Actions
    func openBooking(hospital: HospitalInfo? = nil, trim: ServiceTrim = .reserved, prefill: QuickBookingPrefill? = nil) {
        if isGuestMode {
            requireLoginForAction("예약 접수를 위해 1초 간편 로그인을 진행해 주세요.")
            return
        }
        selectedHospitalForBooking = hospital
        selectedTrimForBooking = trim
        quickBookingPrefill = prefill
        isBookingSheetPresented = true
    }

    func openQuickRebook(from order: BookingItem) {
        let trim = ServiceTrim.from(raw: order.serviceTrim)
        let prefill = QuickBookingPrefill(
            hospitalName: order.hospitalName,
            pickupAddress: order.pickupAddress.isEmpty ? profile.pickupAddress : order.pickupAddress,
            pickupDetailAddress: order.pickupAddress.isEmpty ? profile.detailAddress : "",
            symptomNote: order.symptomNote,
            trim: trim,
            bannerMessage: "🔁 [\(order.hospitalName)] 최근 동행 내역이 1초 자동 입력되었습니다!"
        )
        openBooking(hospital: findHospital(named: order.hospitalName), trim: trim, prefill: prefill)
    }

    func submitOrder(_ order: BookingItem, usedPoints: Int = 0, completion: @escaping (Bool) -> Void) {
        orders.insert(order, at: 0)
        saveLocalOrders()

        // 2-4. 최근 이용 병원 자동 기억 (보안상 도어락·공동현관 비밀번호는 절대 저장하지 않음)
        let cleanHosp = order.hospitalName.trimmingCharacters(in: .whitespacesAndNewlines)
        if !cleanHosp.isEmpty && !cleanHosp.contains("추천 병원") {
            lastBookedHospitalName = cleanHosp
            UserDefaults.standard.set(cleanHosp, forKey: kLastBookedHospital)
            if !favoriteHospitals.contains(cleanHosp) {
                favoriteHospitals.insert(cleanHosp, at: 0)
                if favoriteHospitals.count > 10 { favoriteHospitals = Array(favoriteHospitals.prefix(10)) }
                UserDefaults.standard.set(favoriteHospitals, forKey: kFavoriteHospitals)
            }
        }

        if !order.couponId.isEmpty {
            markCouponUsed(order.couponId)
        }

        if usedPoints > 0 {
            let newPts = max(0, profile.points - usedPoints)
            updatePoints(
                newPoints: newPts,
                logTitle: "🏥 [예약 포인트 차감] \(order.petName) · \(order.hospitalName)",
                delta: usedPoints,
                isEarned: false
            )
        } else {
            saveProfile(syncCloud: true, syncPoints: false)
        }

        FirebaseSyncService.shared.createOrder(order) { synced in
            DispatchQueue.main.async {
                completion(synced)
            }
        }
    }

    func markCouponUsed(_ couponId: String) {
        let cleanId = couponId.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanId.isEmpty, let idx = coupons.firstIndex(where: { $0.id == cleanId }) else { return }
        if !coupons[idx].isUsed {
            coupons[idx].isUsed = true
            writeLocalDataSync(coupons, forKey: kCoupons)
            syncExtendedJsonToCloud(fieldKey: "coupon_list_json", value: coupons)
        }
    }

    func restoreCoupon(_ couponId: String) {
        let cleanId = couponId.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanId.isEmpty, let idx = coupons.firstIndex(where: { $0.id == cleanId }) else { return }
        if coupons[idx].isUsed {
            coupons[idx].isUsed = false
            writeLocalDataSync(coupons, forKey: kCoupons)
            syncExtendedJsonToCloud(fieldKey: "coupon_list_json", value: coupons)
        }
    }

    @discardableResult
    func editOrder(_ updated: BookingItem) -> Bool {
        if let idx = orders.firstIndex(where: { $0.id == updated.id }) {
            guard BookingPricingEngine.isFreeCancellationAllowed(order: orders[idx]) else {
                showToast("⚠️ 이미 가드가 배차를 수락하여 예약을 수정할 수 없습니다.")
                return false
            }
            orders[idx] = updated
            saveLocalOrders()
        }
        FirebaseSyncService.shared.updateOrderDetails(updated) { _ in }
        showToast("✏️ 예약 정보가 수정되었습니다.")
        return true
    }

    func cancelOrder(_ order: BookingItem, reason: String = "보호자 직접 무료 취소") {
        let liveIdx = orders.firstIndex(where: { $0.id == order.id })
        let liveOrder = liveIdx.map { orders[$0] } ?? order
        guard !liveOrder.isCancelled else { return }
        let isAdmin = isAdminUser
        if !isAdmin && !BookingPricingEngine.isFreeCancellationAllowed(order: liveOrder) {
            showToast("⚠️ 이미 가드가 배차를 수락하여 직접 취소할 수 없습니다. 고객센터로 문의해 주세요.")
            return
        }
        let trimmedReason = reason.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanReason = trimmedReason.isEmpty ? "보호자 직접 무료 취소" : trimmedReason
        let statusText = "❌ 예약 취소 (\(cleanReason.prefix(36)))"

        FirebaseSyncService.shared.cancelOrderWithReasonAtomically(
            order: liveOrder,
            reason: cleanReason,
            isAdmin: isAdmin
        ) { [weak self] ok, message, alreadyPointsRefunded in
            guard let self = self else { return }
            guard ok else {
                self.showToast("⚠️ \(message)")
                return
            }

            let now = Int64(Date().timeIntervalSince1970 * 1000)
            if let idx = self.orders.firstIndex(where: { $0.id == liveOrder.id }) {
                self.orders[idx].status = statusText
                self.orders[idx].dispatchStatus = "CANCELLED"
                self.orders[idx].cancelReason = cleanReason
                self.orders[idx].isCompleted = true
                self.orders[idx].encryptedDoorlock = ""
                self.orders[idx].doorlockPurged = true
                self.orders[idx].updatedAt = now
                self.saveLocalOrders()
            }

            let isOwnOrder = self.isOrderOwnedByCurrentUser(liveOrder)
            if !liveOrder.couponId.isEmpty && !isAdmin && isOwnOrder {
                self.restoreCoupon(liveOrder.couponId)
            }

            let refundPoints = BookingPricingEngine.calculateRefundPoints(
                usedPoints: liveOrder.usedPoints,
                symptomNote: liveOrder.symptomNote
            )
            if refundPoints > 0 && !alreadyPointsRefunded {
                if !isAdmin && isOwnOrder {
                    let restored = self.profile.points + refundPoints
                    self.updatePoints(
                        newPoints: restored,
                        logTitle: "🔄 [예약 취소 환불] \(liveOrder.petName) 사용 포인트 전액 환원",
                        delta: refundPoints,
                        isEarned: true
                    )
                } else if isAdmin {
                    let targetUid = !liveOrder.userId.isEmpty ? liveOrder.userId : liveOrder.userEmail
                    FirebaseSyncService.shared.refundUserPoints(userId: targetUid, refundDelta: refundPoints)
                }
            }

            FirebaseSyncService.shared.cancelOrderPgPayment(
                orderId: liveOrder.id,
                cancelReason: cleanReason
            )
            self.showToast("🗑️ [\(liveOrder.petName)] 예약이 취소되었습니다.")
        }
    }

    func updateOrderAsGuard(
        order: BookingItem,
        newStatus: String,
        dispatchStatus: String,
        guardName: String,
        vehicleInfo: String,
        isCompleted: Bool,
        hospitalArrivedAt: Int64? = nil,
        returnPhotoUri: String? = nil,
        clearBodycamLive: Bool = false
    ) {
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        if let idx = orders.firstIndex(where: { $0.id == order.id }) {
            orders[idx].status = newStatus
            orders[idx].dispatchStatus = dispatchStatus
            orders[idx].assignedGuardName = guardName
            orders[idx].vehicleInfo = vehicleInfo
            orders[idx].isCompleted = isCompleted
            if let arrived = hospitalArrivedAt, arrived > 0 {
                orders[idx].hospitalArrivedAt = arrived
            }
            if let retPhoto = returnPhotoUri, !retPhoto.isEmpty {
                orders[idx].returnPhotoUri = retPhoto
            }
            if isCompleted || clearBodycamLive {
                orders[idx].bodycamLiveUrl = ""
            }
            if isCompleted {
                orders[idx].encryptedDoorlock = ""
                orders[idx].doorlockPurged = true
            }
            orders[idx].updatedAt = now
            saveLocalOrders()
        }
        FirebaseSyncService.shared.updateOrderStatus(
            order: order,
            newStatus: newStatus,
            dispatchStatus: dispatchStatus,
            assignedGuardName: guardName,
            vehicleInfo: vehicleInfo,
            isCompleted: isCompleted,
            hospitalArrivedAt: hospitalArrivedAt,
            returnPhotoUri: returnPhotoUri,
            clearBodycamLive: clearBodycamLive
        ) { _ in }
    }

    /// 🔒 Firestore Transaction 원자적 배차 수락 (다중 가드 동시 수락 충돌 차단)
    func acceptOrderAtomicallyAsGuard(
        order: BookingItem,
        guardName: String,
        vehicleInfo: String,
        completion: @escaping (_ success: Bool, _ message: String) -> Void
    ) {
        FirebaseSyncService.shared.acceptOrderAtomically(
            order: order,
            guardName: guardName,
            vehicleInfo: vehicleInfo
        ) { [weak self] ok, msg in
            DispatchQueue.main.async {
                if ok, let self = self {
                    let now = Int64(Date().timeIntervalSince1970 * 1000)
                    if let idx = self.orders.firstIndex(where: { $0.id == order.id }) {
                        self.orders[idx].status = "배차 확정 (\(guardName) 수락)"
                        self.orders[idx].dispatchStatus = "배차 수락"
                        self.orders[idx].assignedGuardName = guardName
                        self.orders[idx].vehicleInfo = vehicleInfo
                        self.orders[idx].dispatchRejectReason = ""
                        self.orders[idx].updatedAt = now
                        self.saveLocalOrders()
                    }
                }
                self?.showToast(msg)
                completion(ok, msg)
            }
        }
    }

    /// 🐾 2단계 픽업 안전 체크리스트 + 탑승 인증 사진 저장
    func savePickupHandoffAsGuard(
        order: BookingItem,
        guardName: String,
        vehicleInfo: String,
        checklist: String,
        note: String,
        pickupPhotoUri: String,
        newStatus: String = "2. 픽업 완료 (아이 탑승 · 병원 이동 중)"
    ) {
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        if let idx = orders.firstIndex(where: { $0.id == order.id }) {
            orders[idx].status = newStatus
            orders[idx].dispatchStatus = "배차 수락"
            orders[idx].assignedGuardName = guardName
            orders[idx].vehicleInfo = vehicleInfo
            orders[idx].pickupSafetyChecklist = checklist
            orders[idx].pickupSafetyNote = note
            if !pickupPhotoUri.isEmpty {
                orders[idx].pickupPhotoUri = pickupPhotoUri
            }
            orders[idx].updatedAt = now
            saveLocalOrders()
        }
        FirebaseSyncService.shared.updateOrderPickupHandoff(
            order: order,
            guardName: guardName,
            vehicleInfo: vehicleInfo,
            checklist: checklist,
            note: note,
            pickupPhotoUri: pickupPhotoUri,
            newStatus: newStatus
        ) { _ in }
        showToast("🐾 [\(order.petName)] 픽업 완료 처리 · 보호자 푸시 & 탑승 기록이 저장되었습니다!")
    }

    /// ⏱️ 3단계 병원 대기 타이머 +30분 연장
    func extendOrderHospitalWaitingAsGuard(order: BookingItem, additionalMinutes: Int = 30) {
        let nextTotal = max(0, order.extraWaitingMinutes) + additionalMinutes
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        if let idx = orders.firstIndex(where: { $0.id == order.id }) {
            orders[idx].extraWaitingMinutes = nextTotal
            orders[idx].updatedAt = now
            saveLocalOrders()
        }
        FirebaseSyncService.shared.extendOrderHospitalWaiting(orderId: order.id, newExtraMinutes: nextTotal) { _ in }
        showToast("⏱️ [\(order.petName)] 병원 대기 시간이 +\(additionalMinutes)분 연장되었습니다 (총 연장 +\(nextTotal)분).")
    }

    func adminDeleteOrder(_ order: BookingItem) {
        orders.removeAll { $0.id == order.id }
        saveLocalOrders()
        FirebaseSyncService.shared.deleteOrderFromCloud(orderId: order.id) { [weak self] ok in
            DispatchQueue.main.async {
                if ok {
                    self?.showToast("🗑️ [\(order.petName)] 예약이 서버 DB에서 영구 삭제되었습니다.")
                } else {
                    self?.showToast("⚠️ 로컬 목록에서 제거되었으나 서버 DB 삭제 권한을 확인해 주세요.")
                }
            }
        }
    }

    func updateOrderReportAsGuard(
        order: BookingItem,
        doctorNote: String,
        prescription: String,
        bodycamLiveUrl: String,
        receiptImageUris: [String]? = nil,
        prescriptionImageUris: [String]? = nil
    ) {
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        if let idx = orders.firstIndex(where: { $0.id == order.id }) {
            orders[idx].doctorNote = doctorNote
            orders[idx].prescription = prescription
            orders[idx].bodycamLiveUrl = bodycamLiveUrl
            if let receipts = receiptImageUris {
                orders[idx].receiptImageUris = Array(receipts.prefix(10))
            }
            if let rxs = prescriptionImageUris {
                orders[idx].prescriptionImageUris = Array(rxs.prefix(10))
            }
            orders[idx].updatedAt = now
            saveLocalOrders()
        }
        FirebaseSyncService.shared.updateOrderMedicalReport(
            orderId: order.id,
            doctorNote: doctorNote,
            prescription: prescription,
            bodycamLiveUrl: bodycamLiveUrl,
            receiptImageUris: receiptImageUris,
            prescriptionImageUris: prescriptionImageUris
        ) { _ in }
    }

    func saveHandOffSignature(order: BookingItem, signerName: String) {
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        if let idx = orders.firstIndex(where: { $0.id == order.id }) {
            orders[idx].handoffSignatureName = signerName
            orders[idx].handoffSignedAt = now
            orders[idx].updatedAt = now
            saveLocalOrders()
        }
        FirebaseSyncService.shared.saveHandOffSignature(orderId: order.id, signerName: signerName) { _ in }
        showToast("✍️ 안심 인계 전자서명이 저장되었습니다.")
    }

    /// 💳 가드 초과 대기·거리 추가금 청구 요청
    func requestExtraFeeAsGuard(
        order: BookingItem,
        amount: Int,
        reason: String,
        extraWaitingMinutes: Int? = nil
    ) {
        guard amount > 0 else { return }
        let localPaid = orders.first(where: { $0.id == order.id })?.extraFeePaid ?? false
        if order.extraFeePaid || localPaid {
            showToast("✅ 이미 보호자 추가금 결제가 완료된 오더입니다.")
            return
        }
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        if let idx = orders.firstIndex(where: { $0.id == order.id }) {
            orders[idx].extraFeeAmount = amount
            orders[idx].extraFeeReason = reason
            orders[idx].extraFeePaid = false
            if let mins = extraWaitingMinutes {
                orders[idx].extraWaitingMinutes = mins
            }
            orders[idx].updatedAt = now
            saveLocalOrders()
        }
        FirebaseSyncService.shared.requestExtraFee(
            orderId: order.id,
            amount: amount,
            reason: reason,
            extraWaitingMinutes: extraWaitingMinutes
        ) { [weak self] ok in
            DispatchQueue.main.async {
                if ok {
                    self?.showToast("💳 추가 요금 \(BaldongTheme.formatWon(amount)) 청구 알림이 보호자에게 발송되었습니다.")
                } else {
                    self?.showToast("⚠️ 추가금 요청이 로컬에 기록되었습니다. 네트워크 상태를 확인해 주세요.")
                }
            }
        }
    }

    /// ✅ 보호자 추가 요금 결제 완료 반영
    func completeExtraFeePayment(order: BookingItem, paymentKey: String, amount: Int) {
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        if let idx = orders.firstIndex(where: { $0.id == order.id }) {
            orders[idx].extraFeePaid = true
            orders[idx].extraFeePaymentKey = paymentKey
            orders[idx].extraFeePaidAt = now
            orders[idx].updatedAt = now
            saveLocalOrders()
        }
        FirebaseSyncService.shared.markExtraFeePaid(
            orderId: order.id,
            paymentKey: paymentKey,
            amount: amount
        ) { [weak self] _ in
            DispatchQueue.main.async {
                self?.showToast("✅ 추가 요금 \(BaldongTheme.formatWon(amount)) 결제가 완료되었습니다!")
            }
        }
    }

    /// 📍 가드 출근 ON/OFF + 담당 권역 스마트 배차 설정 동기화
    func updateGuardDispatchPreferences(
        slot: GuardSlot,
        guardName: String,
        carPlate: String,
        isOnDuty: Bool,
        districts: [String]
    ) {
        let safeDistricts = districts.isEmpty ? ["부산 전체"] : districts
        guardIsOnDuty = isOnDuty
        guardServiceDistricts = safeDistricts
        FirebaseSyncService.shared.syncGuardDispatchPreference(
            slot: slot,
            guardDocId: loggedGuardProfile?.id,
            guardName: guardName,
            carPlate: carPlate,
            isOnDuty: isOnDuty,
            serviceDistricts: safeDistricts
        ) { [weak self] ok in
            DispatchQueue.main.async {
                if ok {
                    let dutyLabel = isOnDuty ? "🟢 출근(배차 수신)" : "🌙 휴무(알림 끄기)"
                    self?.showToast("📍 스마트 배차 설정 저장 완료 · \(dutyLabel) (\(safeDistricts.joined(separator: ", ")))")
                }
            }
        }
    }

    /// 👨‍✈️ 특정 가드의 누적 완료 동행 건수 (실시간 DB + 검증된 오프라인 기본 실적)
    func verifiedTripCount(for guardName: String) -> Int {
        let clean = guardName.replacingOccurrences(of: "가드", with: "").trimmingCharacters(in: .whitespacesAndNewlines)
        let cloudCompleted = orders.filter { o in
            o.isCompleted && !o.isCancelled &&
            (clean.isEmpty || o.assignedGuardName.contains(clean))
        }.count
        let baseline = clean.contains("박찬헌") ? 142 : (clean.contains("김민수") ? 96 : 74)
        return baseline + cloudCompleted
    }

    func completeIdentityVerification(realName: String, phone: String) {
        profile.ownerName = realName
        profile.ownerPhone = phone
        profile.isIdentityVerified = true
        saveProfile(syncCloud: true)
        showToast("🛡️ 본인 실명 안심 인증이 완료되었습니다!")
    }

    func rejectOrderAsGuard(order: BookingItem, reason: String) {
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        if let idx = orders.firstIndex(where: { $0.id == order.id }) {
            orders[idx].status = "배차 조정 중 (재배차 대기)"
            orders[idx].dispatchStatus = "REJECTED"
            orders[idx].assignedGuardName = ""
            orders[idx].dispatchRejectReason = reason
            orders[idx].updatedAt = now
            saveLocalOrders()
        }
        FirebaseSyncService.shared.rejectOrderAsGuard(order: order, reason: reason) { _ in }
    }

    // MARK: - Multi-Pet Management
    func selectActivePet(_ pet: PetProfile) {
        activePetId = pet.id
        if !isShowingDemoPets {
            UserDefaults.standard.set(pet.id, forKey: kActivePetId)
            syncPetsToCloud()
        }
    }

    func savePet(_ pet: PetProfile) {
        var sanitized = pet
        if sanitized.id.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || sanitized.id.hasPrefix("demo_") {
            sanitized.id = UUID().uuidString
        }
        if let idx = pets.firstIndex(where: { $0.id == sanitized.id }) {
            pets[idx] = sanitized
        } else {
            pets.append(sanitized)
        }
        activePetId = sanitized.id
        saveLocalPets()
        syncPetsToCloud()
    }

    func addPet(name: String, species: String, type: String = "", gender: String = "남아", weight: String = "4.0", symptoms: String = "") -> PetProfile {
        let resolvedType = type.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? (species == "강아지" ? "푸들" : "코리안 숏헤어")
            : type.trimmingCharacters(in: .whitespacesAndNewlines)
        let newPet = PetProfile(
            species: species,
            name: name,
            ownerRealName: profile.ownerName,
            type: resolvedType,
            gender: gender,
            neutered: true,
            weight: weight.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "4.0" : weight.trimmingCharacters(in: .whitespacesAndNewlines),
            symptoms: symptoms
        )
        pets.append(newPet)
        activePetId = newPet.id
        saveLocalPets()
        syncPetsToCloud()
        return newPet
    }

    func deletePet(id: String) {
        guard pets.count > 1 else { return }
        pets.removeAll { $0.id == id }
        if activePetId == id {
            activePetId = pets.first?.id ?? ""
        }
        saveLocalPets()
        syncPetsToCloud()
    }

    private func syncPetsToCloud() {
        let summary = "\(activePet.name) (\(activePet.type.isEmpty ? activePet.species : activePet.type), \(activePet.weight.isEmpty ? "4.5" : activePet.weight)kg)"
        var cloudPets = pets
        if let encoded = try? JSONEncoder().encode(cloudPets), encoded.count > 360_000 {
            cloudPets = pets.map { p in
                var copy = p
                copy.photoDataUri = ""
                return copy
            }
        }
        syncExtendedJsonToCloud(
            fieldKey: "multi_pet_list_json",
            value: cloudPets,
            extraFields: [
                "pet": String(summary.prefix(120)),
                "petSummary": String(summary.prefix(120)),
                "active_pet_id": activePetId
            ]
        )
    }

    // MARK: - Points & Rewards
    func updatePoints(newPoints: Int, logTitle: String, delta: Int, isEarned: Bool) {
        profile.points = max(0, newPoints)
        let now = Date()
        let today = BaldongDateFormatters.dotYMD(now)
        let expireDate = Calendar.current.date(byAdding: .year, value: 1, to: now) ?? now
        let expireStr = BaldongDateFormatters.dotYMD(expireDate)

        let log = PointLog(
            title: logTitle,
            amount: delta,
            dateText: today,
            expireDateText: isEarned ? "\(expireStr) 소멸 예정" : "사용 완료",
            isEarned: isEarned
        )
        pointLogs.insert(log, at: 0)
        saveProfile(syncCloud: true, syncPoints: true, syncAddressFields: false)
        saveLocalPointLogs()
        syncExtendedJsonToCloud(fieldKey: "point_logs_json", value: Array(pointLogs.prefix(200)))
    }

    func recordRouletteWin(amount: Int, todayKey: String) {
        profile.lastRouletteDate = todayKey
        updatePoints(
            newPoints: profile.points + amount,
            logTitle: "🎯 매일 출석체크 룰렛 당첨 (+\(amount)P)",
            delta: amount,
            isEarned: true
        )
    }

    // MARK: - Reviews & Event Submissions (Android 1:1)
    func addReview(authorName: String, petInfo: String, rating: Int, serviceType: String, content: String, photoDataUri: String = "") {
        let resolvedAuthor = authorName.isEmpty ? (profile.ownerName.isEmpty ? "발자국 보호자" : profile.ownerName) : authorName
        let resolvedPetInfo = petInfo.isEmpty ? "\(activePet.name) (\(activePet.type))" : petInfo
        let item = ReviewItem(
            authorName: resolvedAuthor,
            petInfo: resolvedPetInfo,
            rating: rating,
            serviceType: serviceType,
            content: content,
            dateText: BaldongDateFormatters.dotYMD(),
            photoDataUri: photoDataUri
        )
        reviews.insert(item, at: 0)
        saveLocalReviews()
        syncReviewsToCloud()

        // 관리자 포털 [포인트·이벤트 검수] 탭으로 생생후기(+3,000P 검토 대상) 자동 전송
        if !isGuestMode {
            FirebaseSyncService.shared.submitPhotoReviewEvent(
                userId: resolvedUserDocId,
                userName: resolvedAuthor,
                userPhone: profile.ownerPhone,
                petInfo: resolvedPetInfo,
                reviewContent: content
            )
        }
    }

    func submitBlogYoutubeEvent(postUrl: String, completion: @escaping (Bool) -> Void) {
        let author = profile.ownerName.isEmpty ? "발자국 보호자" : profile.ownerName
        FirebaseSyncService.shared.submitBlogYoutubeEvent(
            userId: resolvedUserDocId,
            userName: author,
            userPhone: profile.ownerPhone,
            postUrl: postUrl,
            completion: completion
        )
    }

    func deleteReview(_ review: ReviewItem) {
        reviews.removeAll { $0.id == review.id }
        saveLocalReviews()
        syncReviewsToCloud()
    }

    private func syncReviewsToCloud() {
        var cloudReviews = Array(reviews.prefix(50))
        if let encoded = try? JSONEncoder().encode(cloudReviews), encoded.count > 260_000 {
            cloudReviews = cloudReviews.map { r in
                var copy = r
                copy.photoDataUri = ""
                return copy
            }
        }
        syncExtendedJsonToCloud(fieldKey: "reviews_json", value: cloudReviews)
    }

    // MARK: - Health Care Helpers (Medication / Vaccine / Expense)
    func syncCareReminders() {
        CareReminderService.syncAllReminders(
            petName: activePet.name,
            medications: medications,
            vaccines: vaccines
        )
    }

    func toggleMedication(_ item: MedicationItem) {
        if let idx = medications.firstIndex(where: { $0.id == item.id }) {
            medications[idx].isTaken.toggle()
            saveLocalHealth()
            syncCareReminders()
            syncExtendedJsonToCloud(fieldKey: "medication_list_json", value: medications)
        }
    }

    func addMedication(name: String, time: String, dosage: String, note: String) {
        medications.insert(MedicationItem(name: name, time: time, dosage: dosage, note: note), at: 0)
        saveLocalHealth()
        syncCareReminders()
        syncExtendedJsonToCloud(fieldKey: "medication_list_json", value: medications)
    }

    func deleteMedication(id: String) {
        medications.removeAll { $0.id == id }
        saveLocalHealth()
        syncCareReminders()
        syncExtendedJsonToCloud(fieldKey: "medication_list_json", value: medications)
    }

    func toggleVaccine(_ item: VaccineScheduleItem) {
        if let idx = vaccines.firstIndex(where: { $0.id == item.id }) {
            vaccines[idx].isCompleted.toggle()
            saveLocalHealth()
            syncCareReminders()
            syncExtendedJsonToCloud(fieldKey: "vaccine_list_json", value: vaccines)
        }
    }

    func addExpense(title: String, category: String, amount: Int, hospitalOrStore: String, note: String) {
        expenses.insert(
            PetExpenseItem(
                title: title,
                category: category,
                amount: amount,
                dateText: BaldongDateFormatters.dotYMD(),
                hospitalOrStore: hospitalOrStore,
                note: note
            ),
            at: 0
        )
        saveLocalHealth()
        syncExtendedJsonToCloud(fieldKey: "pet_expense_list_json", value: expenses)
    }

    func deleteExpense(id: String) {
        expenses.removeAll { $0.id == id }
        saveLocalHealth()
        syncExtendedJsonToCloud(fieldKey: "pet_expense_list_json", value: expenses)
    }

    private func syncExtendedJsonToCloud<T: Encodable>(
        fieldKey: String,
        value: T,
        extraFields: [String: Any] = [:]
    ) {
        let docId = resolvedUserDocId
        guard !docId.isEmpty else { return }
        guard let data = try? JSONEncoder().encode(value),
              let jsonStr = String(data: data, encoding: .utf8) else { return }
        let ts = nowMillis()
        setLocalTimestamp(ts, for: kLocalExtTsPrefix + fieldKey)
        FirebaseSyncService.shared.syncUserExtendedData(
            userId: docId,
            fieldKey: fieldKey,
            jsonValue: jsonStr,
            timestamp: ts,
            extraFields: extraFields
        )
    }

    // MARK: - Profile & Display Settings
    func saveProfile(
        syncCloud: Bool = true,
        syncPoints: Bool = false,
        syncAddressFields: Bool = true,
        completion: ((Bool) -> Void)? = nil
    ) {
        profile.isLargeFontMode = isLargeFontMode
        if profile.ownerName.trimmingCharacters(in: .whitespacesAndNewlines) == "홍길동" {
            profile.ownerName = ""
        }
        let cleanOwner = profile.ownerName.trimmingCharacters(in: .whitespacesAndNewlines)
        if !cleanOwner.isEmpty && pets.contains(where: { $0.ownerRealName != cleanOwner }) {
            pets = pets.map { pet in
                var copy = pet
                copy.ownerRealName = cleanOwner
                return copy
            }
            saveLocalPets()
        }
        let snapshot = profile
        let ts = nowMillis()
        setLocalTimestamp(ts, for: kLocalProfileTs)
        if syncPoints {
            setLocalTimestamp(ts, for: kLocalPointsTs)
        }
        writeLocalProfileSync(snapshot)

        if syncCloud {
            let petSummary = "\(activePet.name) (\(activePet.type.isEmpty ? activePet.species : activePet.type), \(activePet.weight.isEmpty ? "4.5" : activePet.weight)kg)"
            FirebaseSyncService.shared.syncUserProfile(
                profile: snapshot,
                petSummary: petSummary,
                syncPoints: syncPoints,
                syncAddressFields: syncAddressFields,
                updatedAt: ts
            ) { ok in
                DispatchQueue.main.async {
                    completion?(ok)
                }
            }
        } else {
            completion?(true)
        }
    }

    func toggleLargeFontMode(_ enabled: Bool) {
        isLargeFontMode = enabled
        saveProfile(syncCloud: false)
    }

    // MARK: - Persistence Helpers
    private func generateReferralCode(seed: String) -> String {
        let chars = Array("ABCDEFGHJKLMNPQRSTUVWXYZ23456789")
        // 결정적 FNV-1a 64비트 해시 (Int.min abs 크래시 및 앱 재시작 시 시드 변동 방지)
        var hash: UInt64 = 14695981039346656037
        for byte in seed.utf8 {
            hash ^= UInt64(byte)
            hash = hash &* 1099511628211
        }
        var code = ""
        let count = UInt64(chars.count)
        for _ in 0..<6 {
            code.append(chars[Int(hash % count)])
            hash = (hash / 7) &+ 31
        }
        return code
    }

    private func ensureDefaults() {
        if profile.referralCode.isEmpty {
            profile.referralCode = generateReferralCode(seed: UUID().uuidString)
        }
        if !pets.isEmpty && (activePetId.isEmpty || activePetId.hasPrefix("demo_")) {
            activePetId = pets.first?.id ?? ""
        }

        if pointLogs.isEmpty {
            let now = Date()
            let today = BaldongDateFormatters.dotYMD(now)
            let exp = BaldongDateFormatters.dotYMD(Calendar.current.date(byAdding: .year, value: 1, to: now) ?? now)
            pointLogs = [
                PointLog(
                    title: "🎁 발자국동행 신규 가입 웰컴 포인트",
                    amount: 1000,
                    dateText: today,
                    expireDateText: "\(exp) 소멸 예정",
                    isEarned: true
                )
            ]
        }

        if vaccines.isEmpty {
            vaccines = [
                VaccineScheduleItem(vaccineName: "심장사상충 예방약", targetDate: "매월 1일", cycle: "월 1회", dDay: 7, description: "모기 매개 심장사상충 정기 예방"),
                VaccineScheduleItem(vaccineName: "종합백신 (DHPPL / CVRP)", targetDate: "연 1회 추가접종", cycle: "연 1회", dDay: 30, description: "기초 항체 유지 정기 접종"),
                VaccineScheduleItem(vaccineName: "광견병 예방접종", targetDate: "연 1회 추가접종", cycle: "연 1회", dDay: 60, description: "법정 필수 예방접종")
            ]
        }

        if coupons.isEmpty {
            coupons = [
                CouponItem(
                    id: "welcome",
                    title: "🎉 신규 가입 웰컴 3,000원 쿠폰",
                    discountAmount: 3000,
                    minOrderAmount: 30000,
                    validUntil: "2027.12.31",
                    isUsed: false
                )
            ]
        }
    }

    /// 앱 백그라운드 전환·종료 직전 대기 중인 모든 로컬 데이터를 즉시 디스크에 기록 (유실 원천 차단)
    func flushPendingLocalSaves() {
        ordersSaveWorkItem?.cancel()
        ordersSaveWorkItem = nil
        writeLocalDataSync(orders, forKey: kOrders)
        writeLocalProfileSync(profile)
        writeLocalDataSync(pets, forKey: kPets)
        UserDefaults.standard.set(activePetId, forKey: kActivePetId)
        writeLocalDataSync(reviews, forKey: kReviews)
        writeLocalDataSync(pointLogs, forKey: kPointLogs)
        writeLocalDataSync(medications, forKey: kMedications)
        writeLocalDataSync(vaccines, forKey: kVaccines)
        writeLocalDataSync(expenses, forKey: kExpenses)
        writeLocalDataSync(coupons, forKey: kCoupons)
        UserDefaults.standard.set(favoriteHospitals, forKey: kFavoriteHospitals)
        UserDefaults.standard.set(favoriteAddresses, forKey: kFavoriteAddresses)
    }

    private func writeLocalProfileSync(_ snapshot: GuardianProfile) {
        if let data = try? JSONEncoder().encode(snapshot) {
            UserDefaults.standard.set(data, forKey: kProfile)
        }
    }

    private func writeLocalDataSync<T: Encodable>(_ value: T, forKey key: String) {
        if let data = try? JSONEncoder().encode(value) {
            UserDefaults.standard.set(data, forKey: key)
        }
    }

    private func saveAllLocal() {
        flushPendingLocalSaves()
    }

    private func saveLocalOrders() {
        ordersSaveWorkItem?.cancel()
        let snapshot = orders
        let key = kOrders
        let work = DispatchWorkItem {
            if let data = try? JSONEncoder().encode(snapshot) {
                UserDefaults.standard.set(data, forKey: key)
            }
        }
        ordersSaveWorkItem = work
        persistenceQueue.asyncAfter(deadline: .now() + 0.35, execute: work)
    }

    private func saveLocalPets() {
        writeLocalDataSync(pets, forKey: kPets)
        UserDefaults.standard.set(activePetId, forKey: kActivePetId)
    }

    private func saveLocalReviews() {
        writeLocalDataSync(reviews, forKey: kReviews)
    }

    private func saveLocalPointLogs() {
        writeLocalDataSync(pointLogs, forKey: kPointLogs)
    }

    // MARK: - 단골 병원 / 단골 픽업 주소 즐겨찾기 (Android 100% 동일)
    func toggleFavoriteHospital(_ name: String) {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        if let idx = favoriteHospitals.firstIndex(of: trimmed) {
            favoriteHospitals.remove(at: idx)
            showToast("단골 병원에서 해제되었습니다.")
        } else {
            favoriteHospitals.insert(trimmed, at: 0)
            showToast("⭐ [\(trimmed)] 단골 병원에 등록되었습니다!")
        }
        UserDefaults.standard.set(favoriteHospitals, forKey: kFavoriteHospitals)
        syncExtendedJsonToCloud(fieldKey: "favorite_hospitals_json", value: favoriteHospitals)
    }

    func toggleFavoriteAddress(_ road: String) {
        let trimmed = road.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        if let idx = favoriteAddresses.firstIndex(of: trimmed) {
            favoriteAddresses.remove(at: idx)
            showToast("단골 픽업 주소에서 해제되었습니다.")
        } else {
            favoriteAddresses.insert(trimmed, at: 0)
            showToast("⭐ 단골 픽업 주소로 저장되었습니다!")
        }
        UserDefaults.standard.set(favoriteAddresses, forKey: kFavoriteAddresses)
        syncExtendedJsonToCloud(fieldKey: "favorite_addresses_json", value: favoriteAddresses)
    }

    private func saveLocalHealth() {
        writeLocalDataSync(medications, forKey: kMedications)
        writeLocalDataSync(vaccines, forKey: kVaccines)
        writeLocalDataSync(expenses, forKey: kExpenses)
    }

    private func stripLegacySeededReviews(_ list: [ReviewItem]) -> [ReviewItem] {
        let legacySeededKeys: Set<String> = [
            "김서연 보호자님|2026.03.18",
            "박준호 보호자님|2026.03.12",
            "이하늘 보호자님|2026.03.05"
        ]
        return list.filter { !legacySeededKeys.contains("\($0.authorName)|\($0.dateText)") }
    }

    private func loadLocalState() {
        if let data = UserDefaults.standard.data(forKey: kOrders),
           let decoded = try? JSONDecoder().decode([BookingItem].self, from: data) {
            orders = decoded
        }
        if let data = UserDefaults.standard.data(forKey: kProfile),
           let decoded = try? JSONDecoder().decode(GuardianProfile.self, from: data) {
            profile = decoded
            isLargeFontMode = decoded.isLargeFontMode
        }
        if let data = UserDefaults.standard.data(forKey: kPets),
           let decoded = try? JSONDecoder().decode([PetProfile].self, from: data) {
            pets = decoded
        }
        activePetId = UserDefaults.standard.string(forKey: kActivePetId) ?? ""
        if let data = UserDefaults.standard.data(forKey: kReviews),
           let decoded = try? JSONDecoder().decode([ReviewItem].self, from: data) {
            let cleaned = stripLegacySeededReviews(decoded)
            reviews = cleaned
            if cleaned.count != decoded.count {
                saveLocalReviews()
            }
        }
        if let data = UserDefaults.standard.data(forKey: kPointLogs),
           let decoded = try? JSONDecoder().decode([PointLog].self, from: data) {
            pointLogs = decoded
        }
        if let data = UserDefaults.standard.data(forKey: kMedications),
           let decoded = try? JSONDecoder().decode([MedicationItem].self, from: data) {
            medications = decoded
        }
        if let data = UserDefaults.standard.data(forKey: kVaccines),
           let decoded = try? JSONDecoder().decode([VaccineScheduleItem].self, from: data) {
            vaccines = decoded
        }
        if let data = UserDefaults.standard.data(forKey: kExpenses),
           let decoded = try? JSONDecoder().decode([PetExpenseItem].self, from: data) {
            expenses = decoded
        }
        if let data = UserDefaults.standard.data(forKey: kCoupons),
           let decoded = try? JSONDecoder().decode([CouponItem].self, from: data) {
            coupons = decoded
        }
        if let favH = UserDefaults.standard.stringArray(forKey: kFavoriteHospitals) {
            favoriteHospitals = favH
        }
        if let favA = UserDefaults.standard.stringArray(forKey: kFavoriteAddresses) {
            favoriteAddresses = favA
        }
        lastBookedHospitalName = UserDefaults.standard.string(forKey: kLastBookedHospital) ?? ""
    }

    // MARK: - 🔔 2-5. 5단계 상태별 자동 로컬 푸시 알림 (가드 출발 → 픽업 완료·바디캠 ON → 병원 도착 → 귀가 출발 → 안전 귀가)
    private func dispatchFiveStageNotificationsIfNeeded(previous: [BookingItem], updated: [BookingItem]) {
        guard !isGuestMode, !isAdminUser, loggedGuardProfile == nil, !previous.isEmpty else { return }
        let prevById = Dictionary(uniqueKeysWithValues: previous.map { ($0.id, $0) })
        let defaults = UserDefaults.standard

        for order in updated where isOrderOwnedByCurrentUser(order) {
            guard let prev = prevById[order.id],
                  prev.status != order.status || prev.isCompleted != order.isCompleted else { continue }
            guard !order.isCancelled else { continue }

            let s = order.status
            let pet = order.petName.isEmpty ? "반려동물" : order.petName
            let hosp = order.hospitalName.isEmpty ? "동물병원" : order.hospitalName
            let guardName = order.assignedGuardName.isEmpty ? "담당 가드" : order.assignedGuardName

            let stageKey: String
            let title: String
            let body: String

            if order.isCompleted || s.contains("동행 완료") || s.contains("안전 귀가") || s.contains("귀가 완료") {
                stageKey = "STAGE_5"
                title = "✅ [\(pet)] 안전 귀가 완료!"
                body = "\(hosp) 동행이 안전하게 마무리되었습니다. 디지털 진료 리포트와 영수증을 확인해 주세요."
            } else if s.contains("귀가") || s.contains("복귀") || s.contains("진료 완료") {
                stageKey = "STAGE_4"
                title = "🏠 [\(pet)] 진료 완료 · 안전 귀가 출발"
                body = "진료와 처방약·영수증 수령을 마치고 \(guardName) 가드와 집으로 출발했습니다."
            } else if s.contains("병원 도착") || s.contains("진료 중") || s.contains("진료") || s.contains("병원") {
                stageKey = "STAGE_3"
                title = "🏥 [\(pet)] \(hosp) 도착 · 진료 동행 중"
                body = "\(guardName) 가드가 수의사 진료 과정을 꼼꼼히 동행하며 기록하고 있습니다."
            } else if s.contains("픽업") || s.contains("탑승") || s.contains("바디캠") {
                stageKey = "STAGE_2"
                title = "🔴 [\(pet)] 픽업 완료 · 바디캠 중계 시작"
                body = "\(pet) 아이가 안전하게 탑승해 \(hosp)(으)로 이동합니다. 앱에서 바디캠을 바로 보실 수 있어요."
            } else if s.contains("출발") || s.contains("출동") || s.contains("배차 완료") || s.contains("이동") {
                stageKey = "STAGE_1"
                title = "🛡️ [\(pet)] 담당 가드가 출발했습니다 (\(guardName))"
                body = "\(guardName) 가드가 픽업지로 이동 중입니다. 실시간 위치와 도착 예정 시간을 확인해 보세요."
            } else {
                continue
            }

            let dedupeKey = "\(kStagePushDedupePrefix)\(order.id)_\(stageKey)"
            guard !defaults.bool(forKey: dedupeKey) else { continue }
            defaults.set(true, forKey: dedupeKey)

            let content = UNMutableNotificationContent()
            content.title = title
            content.body = body
            content.sound = .default
            let request = UNNotificationRequest(
                identifier: dedupeKey,
                content: content,
                trigger: nil
            )
            UNUserNotificationCenter.current().add(request) { _ in }
        }
    }
}
