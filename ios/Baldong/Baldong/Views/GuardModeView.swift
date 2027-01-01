import SwiftUI
import CoreLocation
import Combine
import UIKit
import AudioToolbox

// MARK: - 가드 실시간 GPS 송출 매니저 (guard_live 1·2·3호차 + public_tracking 실시간 동기화)
final class GuardLocationBroadcaster: NSObject, ObservableObject, CLLocationManagerDelegate {
    @Published var isBroadcasting: Bool = false
    @Published var lastLat: Double = 35.1576
    @Published var lastLng: Double = 129.0591
    @Published var lastUpdatedText: String = "미송출"
    @Published var authorizationWarning: String? = nil

    private let manager = CLLocationManager()
    private var currentSlot: GuardSlot = .guard1
    private var guardDocId: String = "guard1"
    private var guardName: String = "박찬헌 가드"
    private var carPlate: String = "발동 케어카 1호 (부산 38가 5394)"
    private var activeTokens: [String] = []
    private var lastPublishDate: Date = .distantPast

    private var supportsBackgroundLocation: Bool {
        let modes = Bundle.main.object(forInfoDictionaryKey: "UIBackgroundModes") as? [String] ?? []
        return modes.contains("location")
    }

    override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyBestForNavigation
        manager.distanceFilter = 15
        manager.pausesLocationUpdatesAutomatically = false
        if supportsBackgroundLocation {
            manager.allowsBackgroundLocationUpdates = true
            manager.showsBackgroundLocationIndicator = true
        }
    }

    func updateActiveTokens(_ tokens: [String]) {
        self.activeTokens = tokens
    }

    func switchSlot(_ slot: GuardSlot, guardDocId: String? = nil, guardName: String, carPlate: String, activeTokens: [String]) {
        let trimmedDoc = guardDocId?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let resolvedDoc = trimmedDoc.isEmpty ? slot.rawValue : trimmedDoc
        let wasBroadcasting = isBroadcasting
        if wasBroadcasting && (currentSlot != slot || self.guardDocId != resolvedDoc) {
            publishNow(lat: lastLat, lng: lastLng, isOnline: false)
        }
        self.currentSlot = slot
        self.guardDocId = resolvedDoc
        self.guardName = guardName
        self.carPlate = carPlate
        self.activeTokens = activeTokens
        if wasBroadcasting && authorizationWarning == nil {
            lastPublishDate = Date()
            publishNow(lat: lastLat, lng: lastLng, isOnline: true)
        }
    }

    @discardableResult
    func start(slot: GuardSlot, guardDocId: String? = nil, guardName: String, carPlate: String, activeTokens: [String] = []) -> Bool {
        let trimmedDoc = guardDocId?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        self.currentSlot = slot
        self.guardDocId = trimmedDoc.isEmpty ? slot.rawValue : trimmedDoc
        self.guardName = guardName
        self.carPlate = carPlate
        self.activeTokens = activeTokens

        let status = manager.authorizationStatus
        if status == .denied || status == .restricted {
            authorizationWarning = "위치 권한이 거부되어 실시간 GPS를 송출할 수 없습니다. 아이폰 [설정 > 개인정보 보호 > 위치 서비스]에서 허용해 주세요."
            isBroadcasting = false
            lastUpdatedText = "위치 권한 필요"
            return false
        }
        authorizationWarning = nil
        if supportsBackgroundLocation {
            manager.allowsBackgroundLocationUpdates = true
            manager.showsBackgroundLocationIndicator = true
        }
        if status == .notDetermined {
            manager.requestWhenInUseAuthorization()
        } else if status == .authorizedWhenInUse && supportsBackgroundLocation {
            manager.requestAlwaysAuthorization()
        }
        manager.startUpdatingLocation()
        isBroadcasting = true
        lastPublishDate = Date()
        publishNow(lat: lastLat, lng: lastLng, isOnline: true)
        return true
    }

    func stop() {
        manager.stopUpdatingLocation()
        isBroadcasting = false
        publishNow(lat: lastLat, lng: lastLng, isOnline: false)
    }

    private func publishNow(lat: Double, lng: Double, isOnline: Bool) {
        lastUpdatedText = isOnline ? "송출 중 (\(BaldongDateFormatters.timeHMS()))" : "운행 종료"
        FirebaseSyncService.shared.publishGuardGps(
            slot: currentSlot,
            guardDocId: guardDocId,
            guardName: guardName,
            carPlate: carPlate,
            lat: lat,
            lng: lng,
            isOnline: isOnline,
            activeOrderTokens: isOnline ? activeTokens : []
        )
    }

    func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        DispatchQueue.main.async {
            let status = manager.authorizationStatus
            if status == .denied || status == .restricted {
                self.authorizationWarning = "위치 권한이 거부되어 실시간 GPS를 송출할 수 없습니다. 아이폰 설정에서 위치 권한을 허용해 주세요."
                if self.isBroadcasting {
                    self.stop()
                }
                self.lastUpdatedText = "위치 권한 필요"
            } else if status == .authorizedWhenInUse || status == .authorizedAlways {
                self.authorizationWarning = nil
                if self.isBroadcasting {
                    manager.startUpdatingLocation()
                }
            }
        }
    }

    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let loc = locations.last else { return }
        DispatchQueue.main.async {
            self.lastLat = loc.coordinate.latitude
            self.lastLng = loc.coordinate.longitude
            guard self.isBroadcasting else { return }
            let now = Date()
            if now.timeIntervalSince(self.lastPublishDate) >= 4.0 {
                self.lastPublishDate = now
                self.publishNow(lat: self.lastLat, lng: self.lastLng, isOnline: true)
            }
        }
    }

    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {}
}

// MARK: - 전담 케어 가드 전용 운행 모드 (Android GuardDashboardScreens.kt 1:1 완전 동기화)
struct GuardModeView: View {
    @EnvironmentObject var store: BaldongAppStore
    @StateObject private var broadcaster = GuardLocationBroadcaster()

    @State private var selectedGuardTab: Int = 0 // 0: 📋 배차 오더, 1: 🗺️ 관제 지도
    @State private var orderFilter: Int = 0 // 0: 전체, 1: 배차 대기, 2: 내 배차
    @State private var isOnDuty: Bool = true
    @State private var selectedSlot: GuardSlot = .guard1
    @State private var guardName: String = "박찬헌 가드"
    @State private var carPlate: String = "발동 케어카 1호 (부산 38가 5394)"

    @State private var chatOrder: BookingItem? = nil
    @State private var quickNotifyOrder: BookingItem? = nil
    @State private var reportOrder: BookingItem? = nil
    @State private var pickupHandoffOrder: BookingItem? = nil
    @State private var proxyCertOrder: BookingItem? = nil
    @State private var extraFeeOrderTarget: BookingItem? = nil
    @State private var extraFeeAmountText: String = "8000"
    @State private var extraFeeReasonText: String = "병원 대기 30분 초과 (+30분 연장)"
    @State private var extraFeeOvertimeMinutes: Int = 0
    @State private var showDistrictPicker: Bool = false
    @State private var rejectOrderTarget: BookingItem? = nil
    @State private var completeOrderTarget: BookingItem? = nil
    @State private var showEarningsSheet: Bool = false
    @State private var showBodycamBroadcaster: Bool = false
    @State private var showVehicleChecklistSheet: Bool = false
    @State private var showCompletedHistory: Bool = false
    @State private var showSosConfirm: Bool = false
    @State private var sosReason: String = "현장 긴급 지원 요청 (응급/교통)"
    @State private var showLogoutConfirm: Bool = false
    @State private var seenOrderIds: Set<String>? = nil
    @State private var newlyArrivedOrderBanner: BookingItem? = nil
    @State private var isRefreshingOrders: Bool = false
    @State private var didInitializeGuardMode: Bool = false
    @State private var acceptingOrderId: String? = nil

    // 🔐 도어락 60초 자동 재잠금 상태
    @State private var unlockedDoorlockMap: [String: String] = [:]
    @State private var doorlockUnlockDeadlineMap: [String: Int64] = [:]
    @State private var loadingDoorlockOrderId: String? = nil

    // ⏱️ 병원 대기 타이머 & 5분/초과 경보 상태 + 원핸드 도구 서랍 + 안심톡 미확인 배지
    @State private var liveNowMillis: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
    @State private var warned5MinOrderIds: Set<String> = []
    @State private var warnedOvertimeOrderIds: Set<String> = []
    @State private var expandedToolOrderIds: Set<String> = []
    @State private var guardianChatTimestampsMap: [String: [Int64]] = [:]
    @State private var chatReadTimestampMap: [String: Int64] = [:]
    @State private var dailyVehicleCheckedItems: Set<Int> = []

    @State private var mapCenterLat: Double = 35.1576
    @State private var mapCenterLng: Double = 129.0591
    @State private var mapZoomLevel: Int = 13

    private let liveSecondTimer = Timer.publish(every: 1, on: .main, in: .common).autoconnect()

    // ✅ Android GuardDashboardScreens.kt & Cloud Functions classifyStage() 1:1 호환 6단계
    private let progressionSteps: [(stepNum: Int, shortLabel: String, status: String, dispatch: String, done: Bool)] = [
        (1, "1. 픽업 출동", "1. 픽업 출동 (픽업 장소로 이동 중)", "배차 수락", false),
        (2, "2. 아이 픽업", "2. 픽업 완료 (아이 탑승 · 병원 이동 중)", "배차 수락", false),
        (3, "3. 병원 도착", "3. 병원 도착 (진료·검사 대기 중)", "배차 수락", false),
        (4, "4. 진료 리포트", "4. 진료 완료 (리포트/영수증 전송 완료)", "배차 수락", false),
        (5, "5. 귀가 출발", "5. 귀가 출발 (자택으로 안전 귀가 중)", "배차 수락", false),
        (6, "6. 동행 완료", "6. 동행 완료 (안전 귀가 완료 ✅)", "COMPLETED", true)
    ]

    private func isAcceptedDispatch(_ order: BookingItem) -> Bool {
        let up = order.dispatchStatus.uppercased()
        return up == "ACCEPTED" || order.dispatchStatus.contains("수락") || order.dispatchStatus.contains("확정")
    }

    private func isAssignedToMe(_ order: BookingItem) -> Bool {
        let assigned = order.assignedGuardName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !assigned.isEmpty else { return false }
        let myShort = guardName.replacingOccurrences(of: "가드", with: "").trimmingCharacters(in: .whitespacesAndNewlines)
        return assigned == guardName || (!myShort.isEmpty && assigned.contains(myShort))
    }

    private var activeOrders: [BookingItem] {
        store.orders.filter { !$0.isCompleted && !$0.isCancelled }
    }

    private func isAssignedToOtherGuard(_ order: BookingItem) -> Bool {
        let assigned = order.assignedGuardName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !assigned.isEmpty else { return false }
        return !isAssignedToMe(order)
    }

    private func isWaitingOrder(_ order: BookingItem) -> Bool {
        order.assignedGuardName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ||
            !isAcceptedDispatch(order)
    }

    private func extractCurrentStepNumber(_ order: BookingItem) -> Int {
        if order.isCompleted { return 6 }
        let s = order.status
        if s.contains("6.") || s.contains("동행 완료") || s.contains("안전 귀가 완료") || s.contains("최종 완료") { return 6 }
        if s.contains("5.") || s.contains("귀가 출발") || s.contains("안전 귀가 중") || s.contains("귀가 중") { return 5 }
        if s.contains("4.") || s.contains("진료 완료") || s.contains("리포트") || s.contains("영수증") { return 4 }
        if s.contains("3.") || s.contains("병원 도착") || s.contains("진료 진행") || s.contains("진료·검사") { return 3 }
        if s.contains("2.") || s.contains("픽업 완료") || s.contains("아이 탑승") || s.contains("안전 픽업") { return 2 }
        if s.contains("배차 대기") || s.contains("접수 대기") { return 0 }
        if s.contains("1.") || s.contains("픽업 출동") || s.contains("픽업 출발") || s.contains("이동 중") { return 1 }
        return 0
    }

    private var activeGuardDocId: String {
        let gid = store.loggedGuardProfile?.id.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        return gid.isEmpty ? selectedSlot.rawValue : gid
    }

    private var todayVehicleCheckKey: String {
        let df = DateFormatter()
        df.locale = Locale(identifier: "en_US_POSIX")
        df.dateFormat = "yyyy-MM-dd"
        return "baldong_guard_vehicle_check_\(df.string(from: Date()))"
    }

    private var isTodayVehicleCheckDone: Bool {
        dailyVehicleCheckedItems.count >= 4
    }

    private func loadTodayVehicleChecklist() {
        let saved = UserDefaults.standard.array(forKey: todayVehicleCheckKey) as? [Int] ?? []
        dailyVehicleCheckedItems = Set(saved)
    }

    private func saveTodayVehicleChecklist(_ items: Set<Int>) {
        dailyVehicleCheckedItems = items
        UserDefaults.standard.set(Array(items).sorted(), forKey: todayVehicleCheckKey)
    }

    private func unreadGuardianChatCount(for orderId: String) -> Int {
        let timestamps = guardianChatTimestampsMap[orderId] ?? []
        guard !timestamps.isEmpty else { return 0 }
        let readAt = chatReadTimestampMap[orderId] ?? Int64(UserDefaults.standard.double(forKey: "baldong_guard_chat_read_\(orderId)"))
        return timestamps.filter { $0 > readAt }.count
    }

    private func markChatRead(orderId: String) {
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        chatReadTimestampMap[orderId] = now
        UserDefaults.standard.set(Double(now), forKey: "baldong_guard_chat_read_\(orderId)")
    }

    private func syncChatBadgesForActiveOrders() {
        let ids = activeOrders.map { $0.id }
        FirebaseSyncService.shared.syncGuardChatBadgeListeners(orderIds: ids) { oid, timestamps in
            guardianChatTimestampsMap[oid] = timestamps
            if chatOrder?.id == oid {
                markChatRead(orderId: oid)
            }
        }
    }

    private func acceptOrderAtomically(_ order: BookingItem) {
        guard acceptingOrderId == nil else { return }
        acceptingOrderId = order.id
        store.acceptOrderAtomicallyAsGuard(
            order: order,
            guardName: guardName,
            vehicleInfo: carPlate
        ) { ok, _ in
            acceptingOrderId = nil
            if ok {
                broadcaster.updateActiveTokens(myActiveTrackingTokens)
                if newlyArrivedOrderBanner?.id == order.id {
                    withAnimation { newlyArrivedOrderBanner = nil }
                }
                orderFilter = 2
                UINotificationFeedbackGenerator().notificationOccurred(.success)
            } else {
                UINotificationFeedbackGenerator().notificationOccurred(.error)
            }
        }
    }

    private func triggerWorkflowStep(order: BookingItem, stepNum: Int) {
        guard !isAssignedToOtherGuard(order) else {
            store.showToast("⚠️ 이미 \(order.assignedGuardName)님이 배차한 오더입니다.")
            return
        }
        guard let step = progressionSteps.first(where: { $0.stepNum == stepNum }) else { return }
        switch stepNum {
        case 2:
            pickupHandoffOrder = order
        case 4:
            reportOrder = order
        case 6:
            completeOrderTarget = order
        case 3:
            let arrivedAt = order.hospitalArrivedAt > 0 ? order.hospitalArrivedAt : Int64(Date().timeIntervalSince1970 * 1000)
            store.updateOrderAsGuard(
                order: order,
                newStatus: step.status,
                dispatchStatus: step.dispatch,
                guardName: guardName,
                vehicleInfo: carPlate,
                isCompleted: false,
                hospitalArrivedAt: arrivedAt
            )
            broadcaster.updateActiveTokens(myActiveTrackingTokens)
            store.showToast("🏥 [\(order.petName)] 병원 도착 완료 · 30분 대기 타이머 시작!")
        default:
            store.updateOrderAsGuard(
                order: order,
                newStatus: step.status,
                dispatchStatus: step.dispatch,
                guardName: guardName,
                vehicleInfo: carPlate,
                isCompleted: false
            )
            broadcaster.updateActiveTokens(myActiveTrackingTokens)
            store.showToast("[\(order.petName)] → \(step.shortLabel) 완료")
        }
    }

    private var hasAnyLiveCountdownActive: Bool {
        if !doorlockUnlockDeadlineMap.isEmpty { return true }
        return activeOrders.contains { o in
            isAssignedToMe(o) && extractCurrentStepNumber(o) == 3 && o.hospitalArrivedAt > 0
        }
    }

    private func handleLiveTimerTick() {
        guard hasAnyLiveCountdownActive else { return }
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        liveNowMillis = now

        // 1. 도어락 60초 자동 재잠금 처리
        let expiredDoorlockIds = doorlockUnlockDeadlineMap.compactMap { (oid, deadline) in
            now >= deadline ? oid : nil
        }
        if !expiredDoorlockIds.isEmpty {
            for oid in expiredDoorlockIds {
                doorlockUnlockDeadlineMap.removeValue(forKey: oid)
                unlockedDoorlockMap.removeValue(forKey: oid)
            }
            store.showToast("🔒 보안을 위해 도어락 비밀번호가 자동 재잠금되었습니다.")
        }

        // 2. 3단계 병원 대기 5분 전 / 30분 초과 경보
        for o in activeOrders where isAssignedToMe(o) && extractCurrentStepNumber(o) == 3 && o.hospitalArrivedAt > 0 {
            let totalLimitSec = (BookingPricingEngine.includedWaitingMinutes(for: o.waitingPackageHours) + max(0, o.extraWaitingMinutes)) * 60
            let elapsedSec = Int(max(0, now - o.hospitalArrivedAt) / 1000)
            let remainSec = totalLimitSec - elapsedSec
            if remainSec <= 0 && !warnedOvertimeOrderIds.contains(o.id) {
                warnedOvertimeOrderIds.insert(o.id)
                AudioServicesPlaySystemSound(1005)
                UINotificationFeedbackGenerator().notificationOccurred(.error)
                store.showToast("🚨 [\(o.petName)] 병원 기본 대기 시간이 초과되었습니다! 연장 또는 추가금을 안내해 주세요.")
            } else if remainSec > 0 && remainSec <= 300 && !warned5MinOrderIds.contains(o.id) {
                warned5MinOrderIds.insert(o.id)
                AudioServicesPlaySystemSound(1007)
                UINotificationFeedbackGenerator().notificationOccurred(.warning)
                FirebaseSyncService.shared.requestHospitalWaiting5MinWarning(orderId: o.id)
                store.showToast("⏰ [\(o.petName)] 병원 대기 종료 5분 전! (보호자 사전 알림 자동 발송)")
            }
        }
    }

    private var filteredActiveOrders: [BookingItem] {
        switch orderFilter {
        case 1:
            return activeOrders.filter { isWaitingOrder($0) }
        case 2:
            return activeOrders.filter { isAssignedToMe($0) }
        case 3:
            let districts = store.guardServiceDistricts
            if districts.isEmpty || districts.contains("부산 전체") { return activeOrders }
            return activeOrders.filter { o in
                let hay = "\(o.pickupAddress) \(o.hospitalName)"
                return districts.contains(where: { hay.contains($0) })
            }
        default:
            return activeOrders
        }
    }

    private var myActiveTrackingTokens: [String] {
        // 본인이 실제로 배차 수락/담당한 진행 오더에만 GPS를 송출 (미배정/타 가드 오더 덮어쓰기 차단)
        activeOrders
            .filter { isAssignedToMe($0) }
            .map { $0.resolvedTrackingToken }
    }

    private var completedOrders: [BookingItem] {
        store.orders.filter { order in
            guard order.isCompleted && !order.isCancelled else { return false }
            let assigned = order.assignedGuardName.trimmingCharacters(in: .whitespacesAndNewlines)
            return assigned.isEmpty || isAssignedToMe(order)
        }
    }

    private var unsettledCompletedOrders: [BookingItem] {
        completedOrders.filter { !$0.isSettled && !BookingPricingEngine.isGuardTestOrder($0) }
    }

    private var totalGrossWon: Int {
        unsettledCompletedOrders.reduce(0) { acc, item in
            acc + BookingPricingEngine.guardOrderGrossWon(item)
        }
    }

    private var netEarningsWon: Int {
        unsettledCompletedOrders.reduce(0) { acc, item in
            acc + BookingPricingEngine.guardOrderNetPayoutWon(item)
        }
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                // ✅ Android GuardDashboardScreens.kt 동일: 3탭 커스텀 전환 바 (배차 오더 / 관제 지도 / 마이·정산)
                HStack(spacing: 6) {
                    guardTabButton(index: 0, title: "📋 배차 (\(activeOrders.count))")
                    guardTabButton(index: 1, title: "🗺️ 관제 지도")
                    guardTabButton(index: 2, title: "👤 마이/정산")
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .background(BaldongTheme.background)

                // 🚨 신규 배차 도착 상단 긴급 알림 배너 (어느 탭에 있든 1초 만에 즉시 표시)
                if let fresh = newlyArrivedOrderBanner {
                    newlyArrivedBannerView(fresh)
                }

                if selectedGuardTab == 0 {
                    guardOrdersTabView
                } else if selectedGuardTab == 1 {
                    // ✅ Android GuardDashboardScreens.kt 동일: 한국어 Leaflet 실시간 관제 지도 탭
                    guardControlMapTab
                } else {
                    // ✅ Android GuardMyPageTabScreen 1:1: 가드 전용 마이페이지·기간별 정산·계좌 설정
                    GuardMyPageTabView(
                        guardSlot: selectedSlot,
                        guardName: guardName,
                        carPlate: carPlate,
                        isGpsRunning: broadcaster.isBroadcasting,
                        myCompletedOrders: completedOrders
                    )
                    .environmentObject(store)
                }
            }
            .navigationTitle("🚘 발동 전담 가드 모드")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("💰 정산") {
                        showEarningsSheet = true
                    }
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(BaldongTheme.accentAmber)
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    HStack(spacing: 10) {
                        Button {
                            guard !isRefreshingOrders else { return }
                            isRefreshingOrders = true
                            store.refreshRealtimeOrders(forceServerFetch: true) {
                                isRefreshingOrders = false
                                store.showToast("🔄 최신 예약 목록을 동기화했습니다.")
                            }
                        } label: {
                            Text(isRefreshingOrders ? "⏳" : "🔄")
                                .font(.system(size: 14, weight: .bold))
                        }
                        Button("로그아웃") {
                            showLogoutConfirm = true
                        }
                        .foregroundColor(BaldongTheme.accentRed)
                    }
                }
            }
            .onAppear(perform: handleGuardModeAppear)
            .onChange(of: store.orders, perform: handleOrdersChange)
            .onReceive(liveSecondTimer) { _ in
                handleLiveTimerTick()
            }
            .onDisappear {
                // fullScreenCover(바디캠 송출) 등 하위 모달 열림 시에는 운행 GPS를 끊지 않고,
                // 가드 모드 화면을 실제로 벗어날 때(로그아웃/화면전환)만 GPS/배지 리스너를 중지합니다.
                if store.currentScreen != .driver {
                    if broadcaster.isBroadcasting {
                        broadcaster.stop()
                    }
                    FirebaseSyncService.shared.detachGuardChatBadgeListeners()
                }
            }
            .sheet(item: $chatOrder) { order in
                OrderChatSheet(order: order, isDriver: true, senderName: guardName)
                    .onAppear {
                        markChatRead(orderId: order.id)
                    }
                    .onDisappear {
                        markChatRead(orderId: order.id)
                    }
            }
            .sheet(item: $quickNotifyOrder) { order in
                GuardQuickNotificationSheet(
                    order: order,
                    guardName: guardName
                ) { message in
                    FirebaseSyncService.shared.sendOrderChatMessage(
                        orderId: order.id,
                        sender: guardName,
                        isDriver: true,
                        text: message
                    ) { _ in }
                    store.showToast("🔔 [\(order.petName)] 보호자에게 퀵 알림이 전송되었습니다!")
                }
            }
            .sheet(item: $pickupHandoffOrder) { order in
                GuardPickupHandoffSheet(order: order) { checklist, note, photoUri in
                    store.savePickupHandoffAsGuard(
                        order: order,
                        guardName: guardName,
                        vehicleInfo: carPlate,
                        checklist: checklist,
                        note: note,
                        pickupPhotoUri: photoUri
                    )
                    broadcaster.updateActiveTokens(myActiveTrackingTokens)
                }
            }
            .sheet(item: $proxyCertOrder) { order in
                GuardProxyCertificateSheet(
                    order: order,
                    guardName: guardName,
                    carPlate: carPlate
                )
            }
            .sheet(item: $reportOrder) { order in
                GuardMedicalReportSheet(order: order) { docNote, rx, bodycamUrl, receiptPhotos, rxPhotos in
                    store.updateOrderReportAsGuard(
                        order: order,
                        doctorNote: docNote,
                        prescription: rx,
                        bodycamLiveUrl: bodycamUrl,
                        receiptImageUris: receiptPhotos,
                        prescriptionImageUris: rxPhotos
                    )
                    if extractCurrentStepNumber(order) < 4 {
                        store.updateOrderAsGuard(
                            order: order,
                            newStatus: "4. 진료 완료 (리포트/영수증 전송 완료)",
                            dispatchStatus: "배차 수락",
                            guardName: guardName,
                            vehicleInfo: carPlate,
                            isCompleted: false
                        )
                    }
                    store.showToast("🩺 [\(order.petName)] 진료 리포트 및 사진(\((receiptPhotos.count + rxPhotos.count))장)이 보호자 앱에 저장되었습니다!")
                }
            }
            .sheet(item: $completeOrderTarget) { target in
                GuardStep6CompleteSheet(order: target) { returnPhotoUri in
                    let hadActiveBodycam = !target.bodycamLiveUrl.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                    store.updateOrderAsGuard(
                        order: target,
                        newStatus: "6. 동행 완료 (안전 귀가 완료 ✅)",
                        dispatchStatus: "COMPLETED",
                        guardName: guardName,
                        vehicleInfo: carPlate,
                        isCompleted: true,
                        returnPhotoUri: returnPhotoUri.isEmpty ? nil : returnPhotoUri,
                        clearBodycamLive: true
                    )
                    if hadActiveBodycam {
                        FirebaseSyncService.shared.syncBodycamLiveStatus(
                            orderIds: [target.id],
                            watchUrl: "",
                            isLive: false,
                            slot: selectedSlot,
                            guardDocId: activeGuardDocId,
                            guardName: guardName,
                            carPlate: carPlate,
                            lat: broadcaster.lastLat,
                            lng: broadcaster.lastLng
                        )
                    }
                    unlockedDoorlockMap.removeValue(forKey: target.id)
                    doorlockUnlockDeadlineMap.removeValue(forKey: target.id)
                    broadcaster.updateActiveTokens(myActiveTrackingTokens)
                    store.showToast(
                        hadActiveBodycam
                            ? "✅ [\(target.petName)] 동행 완료 & 바디캠 라이브 상태 자동 종료!"
                            : "✅ [\(target.petName)] 안전 귀가 동행 완료 처리되었습니다!"
                    )
                }
            }
            .sheet(isPresented: $showVehicleChecklistSheet) {
                GuardDailyVehicleChecklistSheet(
                    guardName: guardName,
                    carPlate: carPlate,
                    initialChecked: dailyVehicleCheckedItems
                ) { nextSet in
                    saveTodayVehicleChecklist(nextSet)
                    if nextSet.count >= 4 {
                        store.showToast("✅ 오늘 출차 전 차량 안전·위생 점검(4/4)을 완료했습니다!")
                    }
                }
            }
            .sheet(item: $rejectOrderTarget) { order in
                GuardRejectOrderSheet(order: order) { reason in
                    store.rejectOrderAsGuard(order: order, reason: reason)
                    store.showToast("⚠️ [\(order.petName)] 배차 거절 사유가 관제실에 전달되었습니다.")
                }
            }
            .sheet(isPresented: $showEarningsSheet) {
                GuardEarningsSheet(
                    guardName: guardName,
                    carPlate: carPlate,
                    defaultBankAccount: store.loggedGuardProfile?.bankAccount ?? "",
                    completedOrders: unsettledCompletedOrders,
                    totalGrossWon: totalGrossWon,
                    netEarningsWon: netEarningsWon,
                    adminManualEarningsOverride: store.loggedGuardProfile?.netEarningsOverride ?? 0,
                    onSubmitSettlement: { bankAccount, done in
                        let ids = unsettledCompletedOrders.map { $0.id }
                        guard !ids.isEmpty else {
                            done(false)
                            return
                        }
                        let requestedGross = totalGrossWon
                        let requestedNet = netEarningsWon
                        FirebaseSyncService.shared.submitSettlementRequest(
                            guardName: guardName,
                            carPlate: carPlate,
                            bankAccount: bankAccount,
                            grossAmount: requestedGross,
                            netAmount: requestedNet,
                            orderIds: ids
                        ) { ok in
                            DispatchQueue.main.async {
                                if ok {
                                    store.markOrdersSettledLocally(ids)
                                }
                                store.showToast(
                                    ok
                                        ? "💰 주간 정산 신청(\(BaldongTheme.formatWon(requestedNet)))이 관리자 페이지에 접수되었습니다!"
                                        : "⚠️ 정산 신청 전송에 실패했습니다. 네트워크 확인 후 다시 시도해 주세요."
                                )
                                done(ok)
                            }
                        }
                    }
                )
            }
            .sheet(item: $extraFeeOrderTarget) { target in
                GuardExtraFeeRequestSheet(
                    order: target,
                    initialAmountText: extraFeeAmountText,
                    initialReasonText: extraFeeReasonText,
                    overtimeMinutes: extraFeeOvertimeMinutes,
                    onSubmit: { amount, reason in
                        store.requestExtraFeeAsGuard(
                            order: target,
                            amount: amount,
                            reason: reason,
                            extraWaitingMinutes: nil
                        )
                        extraFeeOrderTarget = nil
                    },
                    onInvalidAmount: {
                        store.showToast("1,000원 이상의 추가 요금을 입력해 주세요.")
                    }
                )
            }
            .fullScreenCover(isPresented: $showBodycamBroadcaster) {
                GuardBodycamBroadcasterView(
                    slot: selectedSlot,
                    guardDocId: activeGuardDocId,
                    guardName: guardName,
                    carPlate: carPlate,
                    liveLat: broadcaster.lastLat,
                    liveLng: broadcaster.lastLng,
                    activeOrders: activeOrders.filter { isAssignedToMe($0) }.isEmpty ? activeOrders : activeOrders.filter { isAssignedToMe($0) }
                ) { orderIds, watchUrl in
                    for oid in orderIds {
                        if let idx = store.orders.firstIndex(where: { $0.id == oid }) {
                            store.orders[idx].bodycamLiveUrl = watchUrl
                        }
                    }
                    let trimmed = watchUrl.trimmingCharacters(in: .whitespacesAndNewlines)
                    store.showToast(
                        trimmed.isEmpty
                            ? "⏹ 바디캠 실시간 송출이 종료되었습니다."
                            : "📹 바디캠 시청 링크가 배차 오더에 자동 반영되었습니다!"
                    )
                }
            }
            .alert("🚨 현장 응급 SOS 발신", isPresented: $showSosConfirm) {
                Button("취소", role: .cancel) {}
                Button("즉시 SOS 발신", role: .destructive) {
                    FirebaseSyncService.shared.sendGuardSosAlert(
                        guardName: guardName,
                        carPlate: carPlate,
                        reason: sosReason,
                        lat: broadcaster.lastLat,
                        lng: broadcaster.lastLng
                    ) { ok in
                        DispatchQueue.main.async {
                            store.showToast(ok ? "🚨 대표자 관제실로 SOS 긴급 경보가 전송되었습니다!" : "로컬 SOS 기록됨 (네트워크 확인)")
                        }
                    }
                }
            } message: {
                Text("대표자 관제실(Admin)과 gate96으로 현재 위치와 함께 SOS 긴급 경보를 발신합니다.")
            }
            .alert("가드 모드 로그아웃", isPresented: $showLogoutConfirm) {
                Button("취소", role: .cancel) {}
                Button("로그아웃", role: .destructive) {
                    isOnDuty = false
                    broadcaster.stop()
                    store.updateGuardDispatchPreferences(
                        slot: selectedSlot,
                        guardName: guardName,
                        carPlate: carPlate,
                        isOnDuty: false,
                        districts: store.guardServiceDistricts
                    )
                    FirebaseSyncService.shared.detachGuardChatBadgeListeners()
                    store.logout()
                }
            } message: {
                Text("운행을 종료하고 로그인 화면으로 돌아가시겠습니까?")
            }
        }
    }

    private func handleGuardModeAppear() {
        guard !didInitializeGuardMode else { return }
        didInitializeGuardMode = true
        loadTodayVehicleChecklist()
        isOnDuty = store.guardIsOnDuty
        if let g = store.loggedGuardProfile {
            guardName = g.name
            carPlate = g.vehicleLabel
            if g.id == "guard2" { selectedSlot = .guard2 }
            else if g.id == "guard3" { selectedSlot = .guard3 }
            else { selectedSlot = .guard1 }
        }
        if seenOrderIds == nil && !store.orders.isEmpty {
            seenOrderIds = Set(store.orders.map { $0.id })
        }
        store.refreshRealtimeOrders(forceServerFetch: true) {
            if seenOrderIds == nil {
                seenOrderIds = Set(store.orders.map { $0.id })
            }
            syncChatBadgesForActiveOrders()
        }
        syncChatBadgesForActiveOrders()
        mapCenterLat = broadcaster.lastLat
        mapCenterLng = broadcaster.lastLng
        if isOnDuty && !broadcaster.isBroadcasting {
            isOnDuty = broadcaster.start(
                slot: selectedSlot,
                guardDocId: activeGuardDocId,
                guardName: guardName,
                carPlate: carPlate,
                activeTokens: myActiveTrackingTokens
            )
        }
    }

    private func handleOrdersChange(_ updatedOrders: [BookingItem]) {
        let currentIds = Set(updatedOrders.map { $0.id })
        if let prev = seenOrderIds {
            if let brandNewWaiting = updatedOrders.first(where: { o in
                !prev.contains(o.id) &&
                    !o.isCompleted &&
                    !o.isCancelled &&
                    isWaitingOrder(o) &&
                    !isAssignedToOtherGuard(o)
            }) {
                withAnimation {
                    newlyArrivedOrderBanner = brandNewWaiting
                    if orderFilter == 2 {
                        orderFilter = 1
                    }
                }
                AudioServicesPlaySystemSound(1007)
                UINotificationFeedbackGenerator().notificationOccurred(.warning)
            }
        }
        seenOrderIds = currentIds
        broadcaster.updateActiveTokens(myActiveTrackingTokens)
        syncChatBadgesForActiveOrders()
    }

    private func newlyArrivedBannerView(_ fresh: BookingItem) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("🔔 신규 배차 도착! (\(fresh.petName))")
                    .font(.system(size: 13.5, weight: .heavy))
                    .foregroundColor(BaldongTheme.accentRedDark)
                Spacer()
                Button("닫기") {
                    withAnimation { newlyArrivedOrderBanner = nil }
                }
                .font(.caption.bold())
                .foregroundColor(BaldongTheme.textSecondary)
            }
            Text("🏥 \(fresh.hospitalName) · ⏰ \(fresh.time)")
                .font(.caption.bold())
                .foregroundColor(BaldongTheme.textPrimary)
            HStack(spacing: 8) {
                Button {
                    selectedGuardTab = 0
                    acceptOrderAtomically(fresh)
                } label: {
                    Text(acceptingOrderId == fresh.id ? "⏳ 수락 처리 중..." : "✅ 즉시 배차 수락")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(BaldongTheme.accentRed)
                        .foregroundColor(.white)
                        .cornerRadius(8)
                }
                .disabled(acceptingOrderId != nil)
                Button {
                    selectedGuardTab = 0
                    orderFilter = 1
                    withAnimation { newlyArrivedOrderBanner = nil }
                } label: {
                    Text("대기목록 보기")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(Color.white)
                        .foregroundColor(BaldongTheme.textPrimary)
                        .cornerRadius(8)
                        .overlay(RoundedRectangle(cornerRadius: 8).stroke(BaldongTheme.border, lineWidth: 1))
                }
            }
        }
        .padding(12)
        .background(Color(hex: 0xFEF2F2))
        .cornerRadius(12)
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.accentRed, lineWidth: 1.5))
        .padding(.horizontal, 14)
        .padding(.bottom, 6)
        .background(BaldongTheme.background)
    }

    private var guardOrdersTabView: some View {
        let allActive = activeOrders
        let waitingCount = allActive.filter { isWaitingOrder($0) }.count
        let myAssignedCount = allActive.filter { isAssignedToMe($0) }.count
        let myDistrictOrders: [BookingItem] = {
            let districts = store.guardServiceDistricts
            if districts.isEmpty || districts.contains("부산 전체") { return allActive }
            return allActive.filter { o in
                let hay = "\(o.pickupAddress) \(o.hospitalName)"
                return districts.contains(where: { hay.contains($0) })
            }
        }()
        let visibleOrders: [BookingItem] = {
            switch orderFilter {
            case 1: return allActive.filter { isWaitingOrder($0) }
            case 2: return allActive.filter { isAssignedToMe($0) }
            case 3: return myDistrictOrders
            default: return allActive
            }
        }()

        return ScrollView {
            LazyVStack(spacing: 12) {
                // 1. 출근/퇴근 근무 상태 + 정산 수익 요약 카드 (Android GuardEarnings 요약 1:1)
                dutyAndEarningsCard

                // 2. 가드 차량 슬롯 & 실시간 GPS 송출 컨트롤
                gpsControlCard

                // 3. 현장 응급 SOS 발신 카드
                sosEmergencyCard

                // 4. 실시간 배차 오더 목록
                VStack(alignment: .leading, spacing: 10) {
                    HStack {
                        Text("📋 실시간 배차 오더 (\(allActive.count)건)")
                            .font(.system(size: 15, weight: .bold))
                            .foregroundColor(BaldongTheme.textPrimary)
                        Spacer()
                        Text("gate96 실시간 연동")
                            .font(.caption2.bold())
                            .foregroundColor(BaldongTheme.accentTealDark)
                    }

                    // 오더 필터 칩 (전체 / 대기 콜 / 내 배차 / 내 담당 권역)
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 6) {
                            orderFilterChip(0, "전체 (\(allActive.count))")
                            orderFilterChip(1, "대기 콜 (\(waitingCount))")
                            orderFilterChip(2, "내 배차 (\(myAssignedCount))")
                            orderFilterChip(3, "📍 내 권역 (\(myDistrictOrders.count))")
                        }
                    }

                    if visibleOrders.isEmpty {
                        Text("현재 조건에 해당하는 동행 오더가 없습니다.")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 24)
                            .baldongCard()
                    } else {
                        LazyVStack(spacing: 10) {
                            ForEach(visibleOrders) { order in
                                guardOrderCard(order)
                            }
                        }
                    }
                }

                // 5. 완료 오더 이력 접기/펼치기
                if !completedOrders.isEmpty {
                    completedOrdersSectionCard
                }
            }
            .padding(14)
        }
        .background(BaldongTheme.background.ignoresSafeArea())
    }

    private var completedOrdersSectionCard: some View {
        VStack(alignment: .leading, spacing: 8) {
            Button {
                withAnimation { showCompletedHistory.toggle() }
            } label: {
                HStack {
                    Text("✅ 완료된 동행 이력 (\(completedOrders.count)건)")
                        .font(.system(size: 13.5, weight: .bold))
                        .foregroundColor(BaldongTheme.accentGreenDark)
                    Spacer()
                    Text(showCompletedHistory ? "접기 ▲" : "펼치기 ▼")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.textSecondary)
                }
                .padding(.vertical, 4)
            }
            .buttonStyle(.plain)

            if showCompletedHistory {
                ForEach(completedOrders.prefix(15)) { item in
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("🐾 \(item.petName) → \(item.hospitalName)")
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.textPrimary)
                            Text("\(item.time) · \(item.estimatedPrice)")
                                .font(.caption2)
                                .foregroundColor(BaldongTheme.textSecondary)
                        }
                        Spacer()
                        Text("완료")
                            .font(.caption2.bold())
                            .padding(.horizontal, 7)
                            .padding(.vertical, 3)
                            .background(BaldongTheme.softGreenBg)
                            .foregroundColor(BaldongTheme.accentGreenDark)
                            .cornerRadius(6)
                    }
                    .padding(10)
                    .background(BaldongTheme.softCardBg)
                    .cornerRadius(10)
                }
            }
        }
        .baldongCard(borderColor: BaldongTheme.softGreenBorder)
    }

    private func orderFilterChip(_ idx: Int, _ title: String) -> some View {
        let sel = (orderFilter == idx)
        return Button {
            withAnimation { orderFilter = idx }
        } label: {
            Text(title)
                .font(.system(size: 11.5, weight: .bold))
                .foregroundColor(sel ? .white : BaldongTheme.textBody)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 7)
                .background(sel ? BaldongTheme.accentTeal : Color.white)
                .cornerRadius(9)
                .overlay(RoundedRectangle(cornerRadius: 9).stroke(sel ? BaldongTheme.accentTealDark : BaldongTheme.border, lineWidth: 1))
        }
        .buttonStyle(.plain)
    }

    private func guardTabButton(index: Int, title: String) -> some View {
        let sel = (selectedGuardTab == index)
        return Button {
            withAnimation { selectedGuardTab = index }
        } label: {
            Text(title)
                .font(.system(size: 13, weight: .bold))
                .foregroundColor(sel ? .white : BaldongTheme.textPrimary)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 10)
                .background(sel ? BaldongTheme.accentSky : Color.white)
                .cornerRadius(12)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(sel ? BaldongTheme.accentSkyDark : BaldongTheme.warmBrown, lineWidth: 1))
        }
        .buttonStyle(.plain)
    }

    // MARK: - 1. 근무 상태 & 정산 수익 요약 카드
    private var dutyAndEarningsCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text("👨‍✈️ \(guardName) · \(isOnDuty ? "운행 출근 중" : "휴식/퇴근")")
                        .font(.system(size: 14.5, weight: .bold))
                        .foregroundColor(BaldongTheme.textPrimary)
                    Text(carPlate)
                        .font(.caption)
                        .foregroundColor(BaldongTheme.textSecondary)
                }
                Spacer()
                Button {
                    if isOnDuty {
                        isOnDuty = false
                        if broadcaster.isBroadcasting {
                            broadcaster.stop()
                        }
                        store.updateGuardDispatchPreferences(
                            slot: selectedSlot,
                            guardName: guardName,
                            carPlate: carPlate,
                            isOnDuty: false,
                            districts: store.guardServiceDistricts
                        )
                    } else {
                        let started = broadcaster.start(slot: selectedSlot, guardDocId: activeGuardDocId, guardName: guardName, carPlate: carPlate, activeTokens: myActiveTrackingTokens)
                        isOnDuty = started
                        store.updateGuardDispatchPreferences(
                            slot: selectedSlot,
                            guardName: guardName,
                            carPlate: carPlate,
                            isOnDuty: started,
                            districts: store.guardServiceDistricts
                        )
                    }
                } label: {
                    Text(isOnDuty ? "🟢 출근 중" : "⚪ 퇴근")
                        .font(.caption.bold())
                        .padding(.horizontal, 11)
                        .padding(.vertical, 6)
                        .background(isOnDuty ? BaldongTheme.accentGreen : BaldongTheme.accentSlate)
                        .foregroundColor(.white)
                        .cornerRadius(16)
                }
            }

            // 🧼 출차 전 일일 차량 안전·위생 4항목 점검 배지 (Android 1:1)
            Button {
                showVehicleChecklistSheet = true
            } label: {
                HStack(spacing: 8) {
                    Text(isTodayVehicleCheckDone ? "✅" : "🧼")
                    Text(
                        isTodayVehicleCheckDone
                            ? "오늘 출차 전 차량 안전·위생 점검 완료 (4/4)"
                            : "출차 전 차량 안전·위생 점검 필요 (\(dailyVehicleCheckedItems.count)/4)"
                    )
                    .font(.caption.bold())
                    .foregroundColor(isTodayVehicleCheckDone ? BaldongTheme.accentGreenDark : BaldongTheme.accentAmberDark)
                    Spacer()
                    Text(isTodayVehicleCheckDone ? "확인" : "점검하기 ➔")
                        .font(.caption2.bold())
                        .foregroundColor(isTodayVehicleCheckDone ? BaldongTheme.accentGreen : BaldongTheme.accentAmber)
                }
                .padding(.horizontal, 10)
                .padding(.vertical, 8)
                .background(isTodayVehicleCheckDone ? BaldongTheme.softGreenBg : BaldongTheme.softAmberBg)
                .cornerRadius(10)
                .overlay(
                    RoundedRectangle(cornerRadius: 10)
                        .stroke(isTodayVehicleCheckDone ? BaldongTheme.softGreenBorder : BaldongTheme.softAmberBorder, lineWidth: 1)
                )
            }
            .buttonStyle(.plain)

            // 📍 권역별 스마트 배차 수신 권역 설정 바
            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Text("📍 스마트 배차 권역: \(store.guardServiceDistricts.joined(separator: ", "))")
                        .font(.caption2.bold())
                        .foregroundColor(BaldongTheme.accentSkyDark)
                        .lineLimit(1)
                    Spacer()
                    Button(showDistrictPicker ? "접기 ▲" : "권역 설정 ▼") {
                        withAnimation { showDistrictPicker.toggle() }
                    }
                    .font(.caption2.bold())
                    .foregroundColor(BaldongTheme.accentSky)
                }
                if showDistrictPicker {
                    let busanDistricts = ["부산 전체", "강서구", "사하구", "부산진구", "해운대구", "수영구", "동래구", "연제구", "남구", "북구", "사상구", "금정구", "기장군", "양산시"]
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 6) {
                            ForEach(busanDistricts, id: \.self) { dist in
                                let selected = store.guardServiceDistricts.contains(dist)
                                Button {
                                    var next: [String]
                                    if dist == "부산 전체" {
                                        next = ["부산 전체"]
                                    } else {
                                        next = store.guardServiceDistricts.filter { $0 != "부산 전체" }
                                        if let idx = next.firstIndex(of: dist) {
                                            next.remove(at: idx)
                                        } else {
                                            next.append(dist)
                                        }
                                        if next.isEmpty { next = ["부산 전체"] }
                                    }
                                    store.updateGuardDispatchPreferences(
                                        slot: selectedSlot,
                                        guardName: guardName,
                                        carPlate: carPlate,
                                        isOnDuty: isOnDuty,
                                        districts: next
                                    )
                                } label: {
                                    Text(dist)
                                        .font(.caption2.bold())
                                        .padding(.horizontal, 9)
                                        .padding(.vertical, 5)
                                        .background(selected ? BaldongTheme.accentSky : Color.white)
                                        .foregroundColor(selected ? .white : BaldongTheme.textPrimary)
                                        .cornerRadius(8)
                                        .overlay(RoundedRectangle(cornerRadius: 8).stroke(selected ? BaldongTheme.accentSkyDark : BaldongTheme.border, lineWidth: 1))
                                }
                            }
                        }
                    }
                }
            }
            .padding(9)
            .background(BaldongTheme.softSkyBg)
            .cornerRadius(10)

            HStack(spacing: 8) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("완료 콜")
                        .font(.caption2)
                        .foregroundColor(BaldongTheme.textSecondary)
                    Text("\(completedOrders.count)건")
                        .font(.system(size: 15, weight: .heavy))
                        .foregroundColor(BaldongTheme.accentSky)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(10)
                .background(BaldongTheme.softSkyBg)
                .cornerRadius(10)

                Button {
                    showEarningsSheet = true
                } label: {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("예상 정산 순수익 (80%) ➔")
                            .font(.caption2.bold())
                            .foregroundColor(BaldongTheme.accentAmberDark)
                        Text(BaldongTheme.formatWon(netEarningsWon))
                            .font(.system(size: 15, weight: .heavy))
                            .foregroundColor(BaldongTheme.accentAmber)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(10)
                    .background(BaldongTheme.softAmberBg)
                    .cornerRadius(10)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softAmberBorder, lineWidth: 1))
                }
                .buttonStyle(.plain)
            }

            // 📹 유튜브 RTMPS 바디캠 직접 송출 진입 버튼 (Android 1:1)
            Button {
                showBodycamBroadcaster = true
            } label: {
                HStack(spacing: 8) {
                    Text("🔴")
                    VStack(alignment: .leading, spacing: 1) {
                        Text("유튜브 바디캠 직접 송출 (RTMPS)")
                            .font(.system(size: 13, weight: .heavy))
                            .foregroundColor(.white)
                        Text("별도 방송 앱 없이 카메라 송출 · 보호자/관제실 자동 연동")
                            .font(.system(size: 10.5))
                            .foregroundColor(Color.white.opacity(0.85))
                    }
                    Spacer()
                    Text("열기 ➔")
                        .font(.caption.bold())
                        .foregroundColor(.white)
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 10)
                .background(Color(hex: 0xDC2626))
                .cornerRadius(12)
            }
            .buttonStyle(.plain)
        }
        .baldongCard(borderColor: BaldongTheme.accentSky)
    }

    private var guardControlMapTab: some View {
        VStack(spacing: 0) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text("🚘 \(guardName) · \(carPlate)")
                        .font(.caption.bold())
                        .foregroundColor(.white)
                    Text("GPS: \(broadcaster.lastUpdatedText) (\(String(format: "%.4f", broadcaster.lastLat)), \(String(format: "%.4f", broadcaster.lastLng)))")
                        .font(.system(size: 10, design: .monospaced))
                        .foregroundColor(Color(hex: 0xCBD5E1))
                }
                Spacer()
                Button {
                    if broadcaster.isBroadcasting {
                        broadcaster.stop()
                        isOnDuty = false
                        store.updateGuardDispatchPreferences(
                            slot: selectedSlot,
                            guardName: guardName,
                            carPlate: carPlate,
                            isOnDuty: false,
                            districts: store.guardServiceDistricts
                        )
                        store.showToast("⏸️ GPS 위치 송출이 종료되고 휴식/퇴근 상태로 전환되었습니다.")
                    } else {
                        let started = broadcaster.start(slot: selectedSlot, guardDocId: activeGuardDocId, guardName: guardName, carPlate: carPlate, activeTokens: myActiveTrackingTokens)
                        isOnDuty = started
                        store.updateGuardDispatchPreferences(
                            slot: selectedSlot,
                            guardName: guardName,
                            carPlate: carPlate,
                            isOnDuty: started,
                            districts: store.guardServiceDistricts
                        )
                        store.showToast(
                            started
                                ? "🟢 실시간 가드 GPS 송출을 시작했습니다."
                                : "⚠️ 위치 권한을 허용해야 GPS 송출을 시작할 수 있습니다."
                        )
                    }
                } label: {
                    Text(broadcaster.isBroadcasting ? "🟢 송출 중" : "📡 송출 시작")
                        .font(.caption2.bold())
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(broadcaster.isBroadcasting ? BaldongTheme.accentGreen : BaldongTheme.accentSky)
                        .foregroundColor(.white)
                        .cornerRadius(12)
                }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .background(BaldongTheme.textPrimary)

            ZStack(alignment: .bottom) {
                BaldongLeafletMapView(
                    bookedHospitalName: activeOrders.first?.hospitalName,
                    guardLat: broadcaster.lastLat,
                    guardLng: broadcaster.lastLng,
                    centerLat: mapCenterLat,
                    centerLng: mapCenterLng,
                    zoomLevel: mapZoomLevel,
                    filterMode: .all,
                    showFilterBar: true
                )
                .ignoresSafeArea(edges: .bottom)

                HStack(spacing: 8) {
                    Button {
                        mapCenterLat = broadcaster.lastLat
                        mapCenterLng = broadcaster.lastLng
                        mapZoomLevel = 15
                    } label: {
                        Text("📍 내 케어카 중심")
                            .font(.caption.bold())
                            .padding(.horizontal, 12)
                            .padding(.vertical, 9)
                            .background(BaldongTheme.textPrimary.opacity(0.9))
                            .foregroundColor(.white)
                            .cornerRadius(18)
                    }

                    Button {
                        showSosConfirm = true
                    } label: {
                        Text("🚨 현장 SOS")
                            .font(.caption.bold())
                            .padding(.horizontal, 12)
                            .padding(.vertical, 9)
                            .background(BaldongTheme.accentRed)
                            .foregroundColor(.white)
                            .cornerRadius(18)
                    }
                }
                .padding(.bottom, 16)
            }
        }
    }

    private var gpsControlCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("📡 실시간 차량 GPS 관제 송출")
                    .font(.subheadline.bold())
                    .foregroundColor(BaldongTheme.textPrimary)
                Spacer()
                Text(broadcaster.isBroadcasting ? "🟢 LIVE 송출 중" : "⚪ 대기 중")
                    .font(.caption.bold())
                    .padding(.horizontal, 9)
                    .padding(.vertical, 5)
                    .background(broadcaster.isBroadcasting ? BaldongTheme.softGreenBg : BaldongTheme.softSlateBg)
                    .foregroundColor(broadcaster.isBroadcasting ? BaldongTheme.accentGreenDark : BaldongTheme.textSecondary)
                    .cornerRadius(10)
            }

            if store.loggedGuardProfile != nil {
                HStack(spacing: 6) {
                    Text("🛡️ 연결 계정: \(activeGuardDocId.uppercased()) · \(carPlate)")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.accentSkyDark)
                        .lineLimit(1)
                    Spacer()
                }
                .padding(.horizontal, 10)
                .padding(.vertical, 8)
                .background(BaldongTheme.softSkyBg)
                .cornerRadius(8)
                .overlay(RoundedRectangle(cornerRadius: 8).stroke(BaldongTheme.softSkyBorder, lineWidth: 1))
            } else {
                HStack(spacing: 6) {
                    ForEach(GuardSlot.allCases) { slot in
                        let sel = (selectedSlot == slot)
                        Button {
                            selectedSlot = slot
                            guardName = slot.defaultGuardName
                            carPlate = slot.defaultCarPlate
                            broadcaster.switchSlot(slot, guardDocId: slot.rawValue, guardName: guardName, carPlate: carPlate, activeTokens: myActiveTrackingTokens)
                        } label: {
                            Text(slot.rawValue.uppercased())
                                .font(.caption.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 8)
                                .background(sel ? BaldongTheme.accentTeal : BaldongTheme.softSlateBg)
                                .foregroundColor(sel ? .white : BaldongTheme.textBody)
                                .cornerRadius(8)
                        }
                        .buttonStyle(.plain)
                    }
                }
            }

            if let warn = broadcaster.authorizationWarning {
                VStack(alignment: .leading, spacing: 6) {
                    Text("⚠️ \(warn)")
                        .font(.caption2.bold())
                        .foregroundColor(BaldongTheme.accentRedDark)
                    Button("아이폰 위치 설정 열기") {
                        if let url = URL(string: UIApplication.openSettingsURLString) {
                            UIApplication.shared.open(url)
                        }
                    }
                    .font(.caption2.bold())
                    .padding(.horizontal, 10)
                    .padding(.vertical, 6)
                    .background(BaldongTheme.accentRed)
                    .foregroundColor(.white)
                    .cornerRadius(8)
                }
                .padding(9)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(BaldongTheme.softRedBg)
                .cornerRadius(9)
                .overlay(RoundedRectangle(cornerRadius: 9).stroke(BaldongTheme.softRedBorder, lineWidth: 1))
            }

            Text("GPS 상태: \(broadcaster.lastUpdatedText) (\(String(format: "%.4f", broadcaster.lastLat)), \(String(format: "%.4f", broadcaster.lastLng)))")
                .font(.caption2.monospaced())
                .foregroundColor(BaldongTheme.textSecondary)

            Button {
                if broadcaster.isBroadcasting {
                    broadcaster.stop()
                    isOnDuty = false
                    store.updateGuardDispatchPreferences(
                        slot: selectedSlot,
                        guardName: guardName,
                        carPlate: carPlate,
                        isOnDuty: false,
                        districts: store.guardServiceDistricts
                    )
                    store.showToast("⏸️ GPS 위치 송출이 종료되고 휴식/퇴근 상태로 전환되었습니다.")
                } else {
                    let started = broadcaster.start(slot: selectedSlot, guardDocId: activeGuardDocId, guardName: guardName, carPlate: carPlate, activeTokens: myActiveTrackingTokens)
                    isOnDuty = started
                    store.updateGuardDispatchPreferences(
                        slot: selectedSlot,
                        guardName: guardName,
                        carPlate: carPlate,
                        isOnDuty: started,
                        districts: store.guardServiceDistricts
                    )
                    if started {
                        store.showToast("🟢 실시간 가드 GPS 송출을 시작했습니다.")
                    } else {
                        store.showToast("⚠️ 위치 권한을 허용해야 GPS 송출을 시작할 수 있습니다.")
                    }
                }
            } label: {
                Text(broadcaster.isBroadcasting ? "⏸️ 실시간 GPS 송출 중지" : "📡 실시간 GPS 위치 송출 시작")
                    .font(.subheadline.bold())
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 12)
                    .background(broadcaster.isBroadcasting ? BaldongTheme.accentSlate : BaldongTheme.accentTeal)
                    .foregroundColor(.white)
                    .cornerRadius(12)
            }
        }
        .baldongCard(borderColor: broadcaster.isBroadcasting ? BaldongTheme.accentTeal : BaldongTheme.warmBrown)
    }

    private var sosEmergencyCard: some View {
        HStack(spacing: 10) {
            VStack(alignment: .leading, spacing: 2) {
                Text("🚨 현장 응급 SOS")
                    .font(.subheadline.bold())
                    .foregroundColor(BaldongTheme.accentRedDark)
                Text("교통사고·아이 응급상황 시 관제실 즉시 알림")
                    .font(.caption2)
                    .foregroundColor(BaldongTheme.textSecondary)
            }
            Spacer()
            Button {
                showSosConfirm = true
            } label: {
                Text("SOS 발신")
                    .font(.caption.bold())
                    .padding(.horizontal, 14)
                    .padding(.vertical, 10)
                    .background(BaldongTheme.accentRed)
                    .foregroundColor(.white)
                    .cornerRadius(10)
            }
        }
        .baldongCard(borderColor: BaldongTheme.accentRed)
    }

    private func guardOrderCard(_ order: BookingItem) -> some View {
        let currentStep = extractCurrentStepNumber(order)
        let isMine = isAssignedToMe(order)
        let isWaiting = isWaitingOrder(order)
        let lockedByOther = isAssignedToOtherGuard(order)
        let unreadCount = unreadGuardianChatCount(for: order.id)
        let isToolsExpanded = expandedToolOrderIds.contains(order.id)
        let hasLiveBodycam = !order.bodycamLiveUrl.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty

        return VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text(order.status)
                    .font(.caption.bold())
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .background(BaldongTheme.softSkyBg)
                    .foregroundColor(BaldongTheme.accentSkyDark)
                    .cornerRadius(8)
                Spacer()
                Text(order.serviceTrim)
                    .font(.caption2.bold())
                    .foregroundColor(BaldongTheme.accentOrange)
            }

            Text("🏥 \(order.hospitalName)")
                .font(.headline)
                .foregroundColor(BaldongTheme.textPrimary)
            Text("🐾 \(order.petName) (\(order.species)) · 보호자: \(order.ownerName)")
                .font(.caption.bold())
                .foregroundColor(BaldongTheme.textBody)
            Text("📍 \(order.pickupAddress)")
                .font(.caption)
                .foregroundColor(BaldongTheme.textSecondary)
            Text("🕒 \(order.time) · \(order.estimatedPrice)")
                .font(.caption)
                .foregroundColor(BaldongTheme.textSecondary)

            let estNet = BookingPricingEngine.guardOrderNetPayoutWon(order)
            if order.estimatedRoundTripKm > 0 || estNet > 0 {
                let isLongTrip = order.distanceSurcharge > 0
                VStack(alignment: .leading, spacing: 3) {
                    HStack {
                        Text(order.estimatedRoundTripKm > 0
                             ? (isLongTrip
                                ? String(format: "🚕 카카오내비 왕복 %.1fkm (거리 +%@)", order.estimatedRoundTripKm, BaldongTheme.formatWon(order.distanceSurcharge))
                                : String(format: "🚕 카카오내비 왕복 %.1fkm (10km 이내)", order.estimatedRoundTripKm))
                             : "🚕 카카오내비 기준 가드 예상 수입")
                            .font(.system(size: 11, weight: .heavy))
                            .foregroundColor(Color(hex: 0x92400E))
                        Spacer()
                        if estNet > 0 {
                            Text("예상 실수령 +\(BaldongTheme.formatWon(estNet))")
                                .font(.system(size: 11.5, weight: .heavy))
                                .foregroundColor(Color(hex: 0x15803D))
                        }
                    }
                    Text(isLongTrip
                         ? "✨ 기본 80% + 거리요금 90% 우대 정산 · 부산·양산 시내 통행료 회사 부담"
                         : "✨ 기본 80% 정산 적용 · 부산·양산 시내 유료도로 통행료 회사 부담")
                        .font(.system(size: 10, weight: .medium))
                        .foregroundColor(Color(hex: 0xB45309))
                }
                .padding(9)
                .background(Color(hex: 0xFFFBEB))
                .cornerRadius(9)
                .overlay(RoundedRectangle(cornerRadius: 9).stroke(isLongTrip ? Color(hex: 0xF59E0B) : Color(hex: 0xFCD34D), lineWidth: 1.2))
            }

            if !order.symptomNote.isEmpty {
                Text("📝 메모: \(order.symptomNote)")
                    .font(.caption)
                    .foregroundColor(BaldongTheme.accentAmberDark)
                    .padding(8)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(BaldongTheme.softAmberBg)
                    .cornerRadius(8)
            }

            // ⏱️ 3단계 병원 대기 30분 실시간 타이머 + 5분/초과 경보 + +30분 연장 + 초과 자동 추가금 청구 (Android 1:1)
            if isMine && currentStep == 3 && order.hospitalArrivedAt > 0 {
                hospitalWaitingTimerBanner(order)
            }

            // 🔒 타 가드 배정 안내 OR 신규 대기 오더 원터치 Transaction 배차 수락/거절
            if lockedByOther {
                Text("🔒 \(order.assignedGuardName)님이 배차 진행 중인 오더입니다.")
                    .font(.caption2.bold())
                    .foregroundColor(BaldongTheme.accentAmberDark)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 7)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(BaldongTheme.softAmberBg)
                    .cornerRadius(8)
            } else if isWaiting {
                HStack(spacing: 8) {
                    Button {
                        acceptOrderAtomically(order)
                    } label: {
                        Text(acceptingOrderId == order.id ? "⏳ 배차 수락 중..." : "✅ 배차 수락하기")
                            .font(.subheadline.bold())
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 12)
                            .background(BaldongTheme.accentTeal)
                            .foregroundColor(.white)
                            .cornerRadius(11)
                    }
                    .disabled(acceptingOrderId != nil)

                    Button {
                        rejectOrderTarget = order
                    } label: {
                        Text("❌ 거절")
                            .font(.caption.bold())
                            .padding(.horizontal, 14)
                            .padding(.vertical, 12)
                            .background(BaldongTheme.softRedBg)
                            .foregroundColor(BaldongTheme.accentRed)
                            .cornerRadius(11)
                            .overlay(RoundedRectangle(cornerRadius: 11).stroke(BaldongTheme.softRedBorder, lineWidth: 1))
                    }
                }
            } else if isMine {
                // 🎯 원핸드 집중 액션 바 (현재 단계 길안내/리포트 + 바디캠 토글 + 대형 ▶ 다음 단계 버튼)
                guardOneHandFocusBar(order: order, currentStep: currentStep, hasLiveBodycam: hasLiveBodycam)
            }

            // 📞 핵심 소통 3버튼 (통화 · 보호자 톡[실시간 미확인 배지] · 퀵알림)
            HStack(spacing: 6) {
                Button {
                    PhoneDialHelper.dial(order.ownerPhone)
                } label: {
                    Text("📞 통화")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(BaldongTheme.accentGreen)
                        .foregroundColor(.white)
                        .cornerRadius(10)
                }

                Button {
                    markChatRead(orderId: order.id)
                    chatOrder = order
                } label: {
                    HStack(spacing: 4) {
                        Text("💬 보호자 톡")
                        if unreadCount > 0 {
                            Text("\(unreadCount)")
                                .font(.system(size: 10, weight: .heavy))
                                .padding(.horizontal, 5)
                                .padding(.vertical, 1)
                                .background(BaldongTheme.accentRed)
                                .foregroundColor(.white)
                                .clipShape(Capsule())
                        }
                    }
                    .font(.caption.bold())
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
                    .background(BaldongTheme.accentSky)
                    .foregroundColor(.white)
                    .cornerRadius(10)
                }

                Button {
                    quickNotifyOrder = order
                } label: {
                    Text("🔔 퀵알림")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(BaldongTheme.accentAmber)
                        .foregroundColor(.white)
                        .cornerRadius(10)
                }
            }

            // 🔑 도어락 복호화 결과 (60초 자동 재잠금 카운트다운 + 즉시 잠금 버튼)
            if let decrypted = unlockedDoorlockMap[order.id], !decrypted.isEmpty {
                let remainSec = max(0, Int(((doorlockUnlockDeadlineMap[order.id] ?? liveNowMillis) - liveNowMillis) / 1000))
                HStack(spacing: 8) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("🔑 출입 비밀번호: \(decrypted)")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.accentAmberDark)
                        Text("⏱️ 보안을 위해 \(remainSec)초 후 자동 재잠금됩니다.")
                            .font(.caption2)
                            .foregroundColor(BaldongTheme.textSecondary)
                    }
                    Spacer()
                    Button {
                        unlockedDoorlockMap.removeValue(forKey: order.id)
                        doorlockUnlockDeadlineMap.removeValue(forKey: order.id)
                        store.showToast("🔒 도어락 출입 정보를 즉시 잠갔습니다.")
                    } label: {
                        Text("🔒 잠금")
                            .font(.caption2.bold())
                            .padding(.horizontal, 9)
                            .padding(.vertical, 6)
                            .background(BaldongTheme.accentSlate)
                            .foregroundColor(.white)
                            .cornerRadius(7)
                    }
                }
                .padding(9)
                .background(BaldongTheme.softAmberBg)
                .cornerRadius(9)
                .overlay(RoundedRectangle(cornerRadius: 9).stroke(BaldongTheme.softAmberBorder, lineWidth: 1))
            }

            if order.extraFeeAmount > 0 {
                Text(
                    order.extraFeePaid
                        ? "✅ 추가 요금 \(BaldongTheme.formatWon(order.extraFeeAmount)) 보호자 결제 완료"
                        : "⏳ 추가 요금 \(BaldongTheme.formatWon(order.extraFeeAmount)) 청구됨 (결제 대기 중)"
                )
                .font(.caption2.bold())
                .foregroundColor(order.extraFeePaid ? BaldongTheme.accentGreenDark : BaldongTheme.accentAmber)
            }

            // 🔧 현장 보조 도구 접이식 서랍 (도어락 / 탑승사진 / 위임장 / 길안내 / 추가금 / 리포트 / 단계 직접 전환)
            if isMine {
                Button {
                    withAnimation(.easeInOut(duration: 0.2)) {
                        if isToolsExpanded {
                            expandedToolOrderIds.remove(order.id)
                        } else {
                            expandedToolOrderIds.insert(order.id)
                        }
                    }
                } label: {
                    HStack {
                        Text("🔧 현장 보조 도구 (도어락·사진·위임장·길안내·단계)")
                            .font(.caption2.bold())
                            .foregroundColor(BaldongTheme.textSecondary)
                        Spacer()
                        Text(isToolsExpanded ? "접기 ▲" : "열기 ▼")
                            .font(.caption2.bold())
                            .foregroundColor(BaldongTheme.accentSkyDark)
                    }
                    .padding(.horizontal, 10)
                    .padding(.vertical, 7)
                    .background(BaldongTheme.softSlateBg)
                    .cornerRadius(8)
                }
                .buttonStyle(.plain)

                if isToolsExpanded {
                    guardSecondaryToolsDrawer(order: order, currentStep: currentStep)
                }
            }
        }
        .baldongCard(borderColor: isMine ? BaldongTheme.accentSky : BaldongTheme.warmBrown)
    }

    // MARK: - 3단계 병원 대기 실시간 타이머 배너
    private func hospitalWaitingTimerBanner(_ order: BookingItem) -> some View {
        let totalLimitMin = BookingPricingEngine.includedWaitingMinutes(for: order.waitingPackageHours) + max(0, order.extraWaitingMinutes)
        let totalLimitSec = totalLimitMin * 60
        let elapsedSec = Int(max(0, liveNowMillis - order.hospitalArrivedAt) / 1000)
        let remainSec = totalLimitSec - elapsedSec
        let isOvertime = remainSec <= 0
        let isWarning5Min = !isOvertime && remainSec <= 300
        let absSec = abs(remainSec)
        let mm = absSec / 60
        let ss = absSec % 60
        let timeStr = String(format: "%02d:%02d", mm, ss)
        let overtimeMinutes = isOvertime ? max(1, (absSec + 59) / 60) : 0
        let autoOvertimeWon = isOvertime
            ? BookingPricingEngine.calculateExtraWaitingFee(overtimeMinutes: overtimeMinutes)
            : BookingPricingEngine.extraWaitPer30Min

        let bgColor: Color = isOvertime ? BaldongTheme.softRedBg : (isWarning5Min ? BaldongTheme.softAmberBg : BaldongTheme.softGreenBg)
        let borderColor: Color = isOvertime ? BaldongTheme.accentRed : (isWarning5Min ? BaldongTheme.accentAmber : BaldongTheme.softGreenBorder)
        let accentText: Color = isOvertime ? BaldongTheme.accentRedDark : (isWarning5Min ? BaldongTheme.accentAmberDark : BaldongTheme.accentGreenDark)

        return VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text(isOvertime ? "🚨 병원 대기 초과" : (isWarning5Min ? "⏰ 대기 종료 5분 전" : "⏱️ 병원 기본 대기 타이머"))
                    .font(.caption.bold())
                    .foregroundColor(accentText)
                Spacer()
                Text(isOvertime ? "+\(timeStr) 초과" : "\(timeStr) 남음")
                    .font(.system(size: 15, weight: .heavy, design: .monospaced))
                    .foregroundColor(accentText)
            }
            Text("\(order.waitingPackageHours > 0 ? "총 \(order.waitingPackageHours)시간 패키지 (기본 30분 포함)" : "기본 30분")\(order.extraWaitingMinutes > 0 ? " + 연장 \(order.extraWaitingMinutes)분" : "") (총 \(totalLimitMin)분 기준)")
                .font(.caption2)
                .foregroundColor(BaldongTheme.textSecondary)

            HStack(spacing: 6) {
                Button {
                    store.extendOrderHospitalWaitingAsGuard(order: order, additionalMinutes: 30)
                    warnedOvertimeOrderIds.remove(order.id)
                    warned5MinOrderIds.remove(order.id)
                } label: {
                    Text("⏱️ +30분 연장")
                        .font(.caption2.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(Color.white)
                        .foregroundColor(BaldongTheme.accentSkyDark)
                        .cornerRadius(8)
                        .overlay(RoundedRectangle(cornerRadius: 8).stroke(BaldongTheme.softSkyBorder, lineWidth: 1))
                }

                Button {
                    if order.extraFeePaid {
                        store.showToast("✅ 이미 보호자 추가금 결제가 완료된 오더입니다.")
                    } else {
                        extraFeeOvertimeMinutes = overtimeMinutes
                        extraFeeAmountText = String(isOvertime ? autoOvertimeWon : 8000)
                        extraFeeReasonText = isOvertime
                            ? "병원 대기 초과 (+\(overtimeMinutes)분 · 10분 3,000원 / 30분 8,000원)"
                            : "병원 대기 30분 초과 (+30분 연장)"
                        extraFeeOrderTarget = order
                    }
                } label: {
                    Text(
                        order.extraFeePaid
                            ? "✅ 추가금 완료"
                            : (isOvertime ? "💳 +\(BaldongTheme.formatWon(autoOvertimeWon)) 청구" : "💳 초과금 청구")
                    )
                        .font(.caption2.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(
                            order.extraFeePaid
                                ? BaldongTheme.accentGreen
                                : (isOvertime ? BaldongTheme.accentRed : BaldongTheme.accentAmber)
                        )
                        .foregroundColor(.white)
                        .cornerRadius(8)
                }
            }
        }
        .padding(10)
        .background(bgColor)
        .cornerRadius(10)
        .overlay(RoundedRectangle(cornerRadius: 10).stroke(borderColor, lineWidth: 1.2))
    }

    // MARK: - 원핸드 집중 액션 바
    private func guardOneHandFocusBar(order: BookingItem, currentStep: Int, hasLiveBodycam: Bool) -> some View {
        let nextStepNum = min(6, max(1, currentStep + 1))
        let nextStep = progressionSteps.first(where: { $0.stepNum == nextStepNum }) ?? progressionSteps[0]

        let isNavAction = !(currentStep == 3 || currentStep == 4)
        let stageShortcutTitle: String = {
            switch currentStep {
            case 0, 1: return "🚕 카카오내비 픽업"
            case 2: return "🚕 카카오내비 병원"
            case 3, 4: return "🩺 리포트 작성"
            default: return "🚕 카카오내비 귀가"
            }
        }()

        return VStack(spacing: 8) {
            HStack(spacing: 6) {
                Button {
                    switch currentStep {
                    case 0, 1, 5:
                        openNavigationToAddress(order.pickupAddress)
                    case 2:
                        openNavigationToHospital(order.hospitalName)
                    default:
                        reportOrder = order
                    }
                } label: {
                    Text(stageShortcutTitle)
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(isNavAction ? Color(hex: 0xFEE500) : BaldongTheme.softSkyBg)
                        .foregroundColor(isNavAction ? Color(hex: 0x191919) : BaldongTheme.accentSkyDark)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(isNavAction ? Color(hex: 0xD97706) : BaldongTheme.softSkyBorder, lineWidth: 1.2))
                }

                Button {
                    showBodycamBroadcaster = true
                } label: {
                    Text(hasLiveBodycam ? "🔴 바디캠 LIVE" : "📹 바디캠")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(hasLiveBodycam ? Color(hex: 0xDC2626) : BaldongTheme.softRedBg)
                        .foregroundColor(hasLiveBodycam ? .white : BaldongTheme.accentRedDark)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softRedBorder, lineWidth: 1))
                }
            }

            Button {
                triggerWorkflowStep(order: order, stepNum: nextStepNum)
            } label: {
                Text(nextStep.done ? "✅ \(nextStep.shortLabel) 확정하기" : "▶ 다음 단계: \(nextStep.shortLabel)")
                    .font(.system(size: 14.5, weight: .heavy))
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 13)
                    .background(nextStep.done ? BaldongTheme.accentTeal : Color(hex: 0x0284C7))
                    .foregroundColor(.white)
                    .cornerRadius(11)
            }
        }
    }

    // MARK: - 접이식 현장 보조 도구 서랍
    private func guardSecondaryToolsDrawer(order: BookingItem, currentStep: Int) -> some View {
        let hasDoorlockContext = order.doorlockLiabilityAgreed ||
            !order.encryptedDoorlock.isEmpty ||
            order.symptomNote.contains("도어락") ||
            order.symptomNote.contains("암호") ||
            order.symptomNote.contains("비번")

        return VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 6) {
                Button {
                    pickupHandoffOrder = order
                } label: {
                    Text(order.pickupPhotoUri.isEmpty ? "📸 탑승 사진" : "📸 탑승 ✓")
                        .font(.caption2.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(BaldongTheme.softGreenBg)
                        .foregroundColor(BaldongTheme.accentGreenDark)
                        .cornerRadius(8)
                        .overlay(RoundedRectangle(cornerRadius: 8).stroke(BaldongTheme.softGreenBorder, lineWidth: 1))
                }

                Button {
                    proxyCertOrder = order
                } label: {
                    Text(order.proxyConsentAgreed ? "📋 위임장 ✓" : "📋 병원 위임장")
                        .font(.caption2.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(Color(hex: 0xEEF2FF))
                        .foregroundColor(Color(hex: 0x4338CA))
                        .cornerRadius(8)
                        .overlay(RoundedRectangle(cornerRadius: 8).stroke(Color(hex: 0xC7D2FE), lineWidth: 1))
                }

                Button {
                    reportOrder = order
                } label: {
                    Text("🩺 리포트")
                        .font(.caption2.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(Color(hex: 0x4F46E5))
                        .foregroundColor(.white)
                        .cornerRadius(8)
                }
            }

            HStack(spacing: 6) {
                Button {
                    if order.extraFeePaid {
                        store.showToast("✅ 이미 보호자 추가금 결제가 완료된 오더입니다.")
                    } else {
                        extraFeeOvertimeMinutes = 0
                        extraFeeAmountText = order.extraFeeAmount > 0 ? String(order.extraFeeAmount) : "8000"
                        extraFeeReasonText = order.extraFeeReason.isEmpty ? "병원 대기 30분 초과 (+30분 연장)" : order.extraFeeReason
                        extraFeeOrderTarget = order
                    }
                } label: {
                    Text(order.extraFeePaid ? "✅ 추가금 완료" : "💳 추가 요금")
                        .font(.caption2.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(order.extraFeePaid ? BaldongTheme.softGreenBg : BaldongTheme.softAmberBg)
                        .foregroundColor(order.extraFeePaid ? BaldongTheme.accentGreenDark : BaldongTheme.accentAmberDark)
                        .cornerRadius(8)
                        .overlay(RoundedRectangle(cornerRadius: 8).stroke(order.extraFeePaid ? BaldongTheme.softGreenBorder : BaldongTheme.softAmberBorder, lineWidth: 1))
                }

                if hasDoorlockContext {
                    Button {
                        unlockDoorlockWith60sAutoRelock(for: order)
                    } label: {
                        Text(loadingDoorlockOrderId == order.id ? "⏳ 복호화..." : "🔓 도어락 (60초)")
                            .font(.caption2.bold())
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 8)
                            .background(BaldongTheme.softSkyBg)
                            .foregroundColor(BaldongTheme.accentSkyDark)
                            .cornerRadius(8)
                            .overlay(RoundedRectangle(cornerRadius: 8).stroke(BaldongTheme.softSkyBorder, lineWidth: 1))
                    }
                    .disabled(loadingDoorlockOrderId == order.id)
                }
            }

            HStack(spacing: 6) {
                Button {
                    openNavigationToAddress(order.pickupAddress)
                } label: {
                    Text("🧭 픽업지 길안내")
                        .font(.caption2.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(Color.white)
                        .foregroundColor(BaldongTheme.accentSkyDark)
                        .cornerRadius(8)
                        .overlay(RoundedRectangle(cornerRadius: 8).stroke(BaldongTheme.softSkyBorder, lineWidth: 1))
                }

                Button {
                    openNavigationToHospital(order.hospitalName)
                } label: {
                    Text("🏥 병원 길안내")
                        .font(.caption2.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(Color.white)
                        .foregroundColor(BaldongTheme.accentGreenDark)
                        .cornerRadius(8)
                        .overlay(RoundedRectangle(cornerRadius: 8).stroke(BaldongTheme.softGreenBorder, lineWidth: 1))
                }
            }

            Text("수동 단계 전환 (현재 \(currentStep)/6단계)")
                .font(.caption2.bold())
                .foregroundColor(BaldongTheme.textSecondary)
                .padding(.top, 2)

            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible()), GridItem(.flexible())], spacing: 6) {
                ForEach(progressionSteps, id: \.stepNum) { step in
                    let isDoneStep = step.stepNum <= currentStep
                    Button {
                        triggerWorkflowStep(order: order, stepNum: step.stepNum)
                    } label: {
                        Text(step.shortLabel)
                            .font(.system(size: 10.5, weight: .bold))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 7)
                            .background(
                                step.done
                                    ? BaldongTheme.accentTeal
                                    : (isDoneStep ? BaldongTheme.softSkyBg : Color.white)
                            )
                            .foregroundColor(
                                step.done
                                    ? .white
                                    : (isDoneStep ? BaldongTheme.accentSkyDark : BaldongTheme.textPrimary)
                            )
                            .cornerRadius(7)
                            .overlay(
                                RoundedRectangle(cornerRadius: 7)
                                    .stroke(isDoneStep ? BaldongTheme.accentSky : BaldongTheme.border, lineWidth: 1)
                            )
                    }
                }
            }
        }
        .padding(10)
        .background(BaldongTheme.softCardBg)
        .cornerRadius(10)
    }

    private func unlockDoorlockWith60sAutoRelock(for order: BookingItem) {
        loadingDoorlockOrderId = order.id
        FirebaseSyncService.shared.decryptOrderDoorlock(orderId: order.id) { ok, plaintext in
            loadingDoorlockOrderId = nil
            let deadline = Int64(Date().timeIntervalSince1970 * 1000) + 60_000
            if ok && !plaintext.isEmpty {
                unlockedDoorlockMap[order.id] = plaintext
                doorlockUnlockDeadlineMap[order.id] = deadline
                liveNowMillis = Int64(Date().timeIntervalSince1970 * 1000)
                store.showToast("🔓 도어락 복호화 완료 (60초 뒤 자동 재잠금 · 감사 로그 기록)")
            } else if ok {
                unlockedDoorlockMap[order.id] = "보호자 직접 인계 또는 메모 참조"
                doorlockUnlockDeadlineMap[order.id] = deadline
                liveNowMillis = Int64(Date().timeIntervalSince1970 * 1000)
                store.showToast("ℹ️ 별도 암호화 도어락이 등록되지 않은 오더입니다.")
            } else if !order.doorlockPurged && !order.encryptedDoorlock.isEmpty {
                let localPlain = DoorlockSecurityHelper.decrypt(order.encryptedDoorlock)
                if !localPlain.isEmpty {
                    unlockedDoorlockMap[order.id] = localPlain
                    doorlockUnlockDeadlineMap[order.id] = deadline
                    liveNowMillis = Int64(Date().timeIntervalSince1970 * 1000)
                    store.showToast("🔓 로컬 안전 복호화 완료 (60초 뒤 자동 재잠금)")
                } else {
                    store.showToast("⚠️ 서버 도어락 복호화에 실패했습니다. 보호자 안심톡을 확인해 주세요.")
                }
            } else {
                store.showToast("⚠️ 서버 도어락 복호화에 실패했습니다. 보호자 안심톡을 확인해 주세요.")
            }
        }
    }

    private func openNavigationToHospital(_ hospitalName: String) {
        if let h = store.findHospital(named: hospitalName) {
            let encName = h.name.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? "Hospital"
            let candidates = [
                "kakaonavi://navigate?name=\(encName)&x=\(h.lng)&y=\(h.lat)&coord_type=wgs84",
                "kakaomap://route?ep=\(h.lat),\(h.lng)&by=CAR",
                "tmap://route?goalname=\(encName)&goalx=\(h.lng)&goaly=\(h.lat)",
                "nmap://route/car?dlat=\(h.lat)&dlng=\(h.lng)&dname=\(encName)&appname=com.baldong.app",
                "https://map.kakao.com/link/to/\(encName),\(h.lat),\(h.lng)"
            ]
            for urlStr in candidates {
                if let url = URL(string: urlStr), UIApplication.shared.canOpenURL(url) {
                    UIApplication.shared.open(url)
                    return
                }
            }
            if let fallback = URL(string: "https://maps.apple.com/?daddr=\(h.lat),\(h.lng)&dirflg=d") {
                UIApplication.shared.open(fallback)
            }
        } else {
            openNavigationToAddress(hospitalName)
        }
    }

    private func openNavigationToAddress(_ rawAddress: String) {
        let cleaned = rawAddress
            .replacingOccurrences(of: #"\[[^\]]+\]"#, with: "", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleaned.isEmpty else {
            selectedGuardTab = 1
            return
        }
        let enc = cleaned.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? ""
        let candidates = [
            "kakaomap://search?q=\(enc)",
            "tmap://search?name=\(enc)",
            "nmap://search?query=\(enc)&appname=com.baldong.app",
            "https://map.kakao.com/link/search/\(enc)"
        ]
        for urlStr in candidates {
            if let url = URL(string: urlStr), UIApplication.shared.canOpenURL(url) {
                UIApplication.shared.open(url)
                return
            }
        }
        if let fallback = URL(string: "https://map.kakao.com/link/search/\(enc)") {
            UIApplication.shared.open(fallback)
        }
    }
}

// MARK: - 가드 원터치 퀵 알림 발송 시트 (Android GuardQuickNotificationDialog 1:1)
private struct GuardQuickNotificationSheet: View {
    let order: BookingItem
    let guardName: String
    let onSend: (String) -> Void
    @Environment(\.dismiss) private var dismiss

    private var templates: [String] {
        [
            "🚗 [\(guardName)] \(order.petName) 픽업 장소로 출발했습니다! 안전하게 모시겠습니다.",
            "🐾 \(order.petName) 아이를 안전하게 픽업하여 \(order.hospitalName)(으)로 이동 중입니다.",
            "🏥 \(order.hospitalName)에 도착하여 접수를 완료했습니다. 진료 대기 중입니다.",
            "🩺 수의사 진료가 시작되었습니다. 진료 소견 및 영수증 확인 후 바로 안내드리겠습니다.",
            "💊 진료 및 처방 수령이 완료되어 자택으로 안전 귀가 출발합니다!",
            "🏠 \(order.petName) 아이가 자택에 안전하게 도착했습니다. 오늘도 이용해 주셔서 감사합니다 🐾"
        ]
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 10) {
                    Text("보호자(\(order.ownerName))에게 보낼 퀵 안내 문구를 선택하세요.")
                        .font(.caption)
                        .foregroundColor(BaldongTheme.textSecondary)

                    ForEach(templates, id: \.self) { msg in
                        Button {
                            onSend(msg)
                            dismiss()
                        } label: {
                            Text(msg)
                                .font(.system(size: 13, weight: .medium))
                                .foregroundColor(BaldongTheme.textPrimary)
                                .multilineTextAlignment(.leading)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .padding(13)
                                .background(Color.white)
                                .cornerRadius(12)
                                .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.warmBrown, lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("🔔 보호자 퀵 알림 발송")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
        }
    }
}

// MARK: - 가드 진료 리포트(수의사 소견·처방전·바디캠 URL) 작성 시트
private struct AttachedReportPhoto: Identifiable, Hashable {
    let id = UUID()
    let uri: String
}

private struct GuardMedicalReportSheet: View {
    let order: BookingItem
    let onSave: (String, String, String, [String], [String]) -> Void
    @Environment(\.dismiss) private var dismiss

    @State private var doctorNote: String = ""
    @State private var prescription: String = ""
    @State private var bodycamLiveUrl: String = ""
    @State private var receiptPhotos: [AttachedReportPhoto] = []
    @State private var prescriptionPhotos: [AttachedReportPhoto] = []

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    Text("[\(order.petName)] \(order.hospitalName) 진료 결과 및 바디캠 정보를 기록하면 보호자 앱 [영수증·리포트]에 즉시 반영됩니다.")
                        .font(.caption)
                        .foregroundColor(BaldongTheme.textSecondary)

                    VStack(alignment: .leading, spacing: 6) {
                        Text("🩺 수의사 진료 소견")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.textPrimary)
                        TextEditor(text: $doctorNote)
                            .frame(minHeight: 90)
                            .padding(6)
                            .background(Color.white)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.warmBrown, lineWidth: 1))
                    }

                    VStack(alignment: .leading, spacing: 6) {
                        Text("💊 처방 및 복약 안내")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.textPrimary)
                        TextEditor(text: $prescription)
                            .frame(minHeight: 70)
                            .padding(6)
                            .background(Color.white)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.warmBrown, lineWidth: 1))
                    }

                    VStack(alignment: .leading, spacing: 6) {
                        Text("📹 바디캠 라이브/영상 링크 (선택)")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.textPrimary)
                        TextField("https://...", text: $bodycamLiveUrl)
                            .keyboardType(.URL)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                            .padding(10)
                            .background(Color.white)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.warmBrown, lineWidth: 1))
                    }

                    // 🧾 병원 영수증 사진 첨부/촬영 (최대 10장)
                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Text("🧾 병원 영수증 사진 (\(receiptPhotos.count)/10)")
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.textPrimary)
                            Spacer()
                            if receiptPhotos.count < 10 {
                                BaldongPhotoPickerButton(
                                    title: "영수증 추가",
                                    maxDimension: 720,
                                    maxCharLength: 42_000,
                                    showCameraButton: true,
                                    tintColor: BaldongTheme.accentSky
                                ) { uri in
                                    if receiptPhotos.count < 10 {
                                        receiptPhotos.append(AttachedReportPhoto(uri: uri))
                                    }
                                }
                            }
                        }
                        if !receiptPhotos.isEmpty {
                            ScrollView(.horizontal, showsIndicators: false) {
                                HStack(spacing: 8) {
                                    ForEach(receiptPhotos) { photo in
                                        ZStack(alignment: .topTrailing) {
                                            BaldongCloudImageView(uri: photo.uri, contentMode: .fill, cornerRadius: 8)
                                                .frame(width: 74, height: 74)
                                            Button {
                                                receiptPhotos.removeAll { $0.id == photo.id }
                                            } label: {
                                                Image(systemName: "xmark.circle.fill")
                                                    .foregroundColor(BaldongTheme.accentRed)
                                                    .background(Circle().fill(Color.white))
                                            }
                                            .offset(x: 4, y: -4)
                                        }
                                    }
                                }
                                .padding(.top, 4)
                            }
                        }
                    }
                    .baldongCard(borderColor: BaldongTheme.softSkyBorder)

                    // 💊 처방전 · 진료기록 사진 첨부/촬영 (최대 10장)
                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Text("💊 처방전 · 진료기록 사진 (\(prescriptionPhotos.count)/10)")
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.textPrimary)
                            Spacer()
                            if prescriptionPhotos.count < 10 {
                                BaldongPhotoPickerButton(
                                    title: "처방전 추가",
                                    maxDimension: 720,
                                    maxCharLength: 42_000,
                                    showCameraButton: true,
                                    tintColor: BaldongTheme.accentTeal
                                ) { uri in
                                    if prescriptionPhotos.count < 10 {
                                        prescriptionPhotos.append(AttachedReportPhoto(uri: uri))
                                    }
                                }
                            }
                        }
                        if !prescriptionPhotos.isEmpty {
                            ScrollView(.horizontal, showsIndicators: false) {
                                HStack(spacing: 8) {
                                    ForEach(prescriptionPhotos) { photo in
                                        ZStack(alignment: .topTrailing) {
                                            BaldongCloudImageView(uri: photo.uri, contentMode: .fill, cornerRadius: 8)
                                                .frame(width: 74, height: 74)
                                            Button {
                                                prescriptionPhotos.removeAll { $0.id == photo.id }
                                            } label: {
                                                Image(systemName: "xmark.circle.fill")
                                                    .foregroundColor(BaldongTheme.accentRed)
                                                    .background(Circle().fill(Color.white))
                                            }
                                            .offset(x: 4, y: -4)
                                        }
                                    }
                                }
                                .padding(.top, 4)
                            }
                        }
                    }
                    .baldongCard(borderColor: BaldongTheme.softGreenBorder)

                    Button {
                        onSave(
                            doctorNote.trimmingCharacters(in: .whitespacesAndNewlines),
                            prescription.trimmingCharacters(in: .whitespacesAndNewlines),
                            bodycamLiveUrl.trimmingCharacters(in: .whitespacesAndNewlines),
                            receiptPhotos.map { $0.uri },
                            prescriptionPhotos.map { $0.uri }
                        )
                        dismiss()
                    } label: {
                        Text("🩺 진료 리포트 보호자에게 전송")
                            .font(.headline)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 14)
                            .background(Color(hex: 0x4F46E5))
                            .foregroundColor(.white)
                            .cornerRadius(12)
                    }
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("🩺 진료 리포트 작성")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
            .onAppear {
                doctorNote = order.doctorNote
                prescription = order.prescription
                bodycamLiveUrl = order.bodycamLiveUrl
                receiptPhotos = order.receiptImageUris.map { AttachedReportPhoto(uri: $0) }
                prescriptionPhotos = order.prescriptionImageUris.map { AttachedReportPhoto(uri: $0) }
            }
        }
    }
}

// MARK: - 가드 배차 거절 사유 선택 시트
private struct GuardRejectOrderSheet: View {
    let order: BookingItem
    let onReject: (String) -> Void
    @Environment(\.dismiss) private var dismiss

    @State private var selectedReason: String = "동시간대 다른 동행 건과 일정 중복"
    private let reasons = [
        "동시간대 다른 동행 건과 일정 중복",
        "픽업 지역 원거리로 정시 도착 불가",
        "차량 점검 / 현장 긴급 상황 발생",
        "대형견 / 특수 케어 장비 별도 배차 필요"
    ]

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 12) {
                Text("[\(order.petName)] \(order.hospitalName) 배차를 거절하고 관제실 재배차를 요청합니다.")
                    .font(.subheadline.bold())
                    .foregroundColor(BaldongTheme.textPrimary)

                ForEach(reasons, id: \.self) { reason in
                    let sel = selectedReason == reason
                    Button {
                        selectedReason = reason
                    } label: {
                        HStack {
                            Image(systemName: sel ? "checkmark.circle.fill" : "circle")
                                .foregroundColor(sel ? BaldongTheme.accentRed : BaldongTheme.border)
                            Text(reason)
                                .font(.subheadline)
                                .foregroundColor(BaldongTheme.textPrimary)
                            Spacer()
                        }
                        .padding(12)
                        .background(sel ? BaldongTheme.softRedBg : Color.white)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(sel ? BaldongTheme.accentRed : BaldongTheme.border, lineWidth: 1))
                    }
                    .buttonStyle(.plain)
                }

                Spacer()

                Button {
                    onReject(selectedReason)
                    dismiss()
                } label: {
                    Text("❌ 배차 거절 및 재배차 요청")
                        .font(.headline)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 14)
                        .background(BaldongTheme.accentRed)
                        .foregroundColor(.white)
                        .cornerRadius(12)
                }
            }
            .padding(16)
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("배차 거절 사유")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
        }
    }
}

// MARK: - 가드 정산/수익 대시보드 + 주간 정산 신청 시트 (Android GuardEarningsDialog 1:1)
private struct GuardEarningsSheet: View {
    let guardName: String
    let carPlate: String
    let defaultBankAccount: String
    let completedOrders: [BookingItem]
    let totalGrossWon: Int
    let netEarningsWon: Int
    var adminManualEarningsOverride: Int = 0
    let onSubmitSettlement: (String, @escaping (Bool) -> Void) -> Void
    @Environment(\.dismiss) private var dismiss

    @State private var bankAccountInput: String = ""
    @State private var isSubmitting: Bool = false
    @State private var settlementSubmitted: Bool = false

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    VStack(alignment: .leading, spacing: 8) {
                        Text("💰 \(guardName) 정산 현황")
                            .font(.headline)
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text(carPlate)
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)

                        Divider()

                        statRow("완료 동행 건수", "\(completedOrders.count)건", BaldongTheme.textPrimary)
                        statRow("완료 미정산 결제액 (100%)", BaldongTheme.formatWon(totalGrossWon), BaldongTheme.textBody)
                        statRow("플랫폼 운영 수수료 (기본 20% · 거리 10%)", "-\(BaldongTheme.formatWon(max(0, totalGrossWon - netEarningsWon)))", BaldongTheme.accentRed)
                        Divider()
                        statRow("가드 최종 정산 예상액 (기본 80% · 거리 90%)", BaldongTheme.formatWon(netEarningsWon), BaldongTheme.accentAmber)
                        if adminManualEarningsOverride > 0 {
                            statRow("📌 관리자 수동 조정액 (참고)", BaldongTheme.formatWon(adminManualEarningsOverride), BaldongTheme.accentSky)
                        }
                    }
                    .baldongCard(borderColor: BaldongTheme.accentAmber)

                    // 주간 정산 계좌 입력 & 정산 신청 (Firestore settlement_requests 연동)
                    VStack(alignment: .leading, spacing: 8) {
                        Text("🏦 주간 정산 입금 신청 (gate96 실시간 전송)")
                            .font(.subheadline.bold())
                            .foregroundColor(BaldongTheme.textPrimary)
                        TextField("입금받을 은행명 · 계좌번호 (예: 카카오뱅크 3333-...)", text: $bankAccountInput)
                            .font(.caption)
                            .padding(10)
                            .background(BaldongTheme.softCardBg)
                            .cornerRadius(9)
                            .overlay(RoundedRectangle(cornerRadius: 9).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))

                        Button {
                            let cleanBank = bankAccountInput.trimmingCharacters(in: .whitespacesAndNewlines)
                            guard !cleanBank.isEmpty, !isSubmitting, !settlementSubmitted else { return }
                            isSubmitting = true
                            onSubmitSettlement(cleanBank) { ok in
                                isSubmitting = false
                                if ok {
                                    settlementSubmitted = true
                                }
                            }
                        } label: {
                            Text(
                                isSubmitting
                                    ? "⏳ 정산 신청 전송 중..."
                                    : (settlementSubmitted ? "✅ 주간 정산 신청 완료" : "💰 \(BaldongTheme.formatWon(netEarningsWon)) 주간 정산 신청")
                            )
                                .font(.subheadline.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                                .background((isSubmitting || settlementSubmitted || netEarningsWon <= 0 || bankAccountInput.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty) ? Color.gray : BaldongTheme.accentAmber)
                                .foregroundColor(.white)
                                .cornerRadius(10)
                        }
                        .disabled(isSubmitting || settlementSubmitted || netEarningsWon <= 0 || bankAccountInput.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                    }
                    .baldongCard()

                    VStack(alignment: .leading, spacing: 8) {
                        Text("📋 완료 건별 정산 내역")
                            .font(.subheadline.bold())
                            .foregroundColor(BaldongTheme.textPrimary)

                        if completedOrders.isEmpty {
                            Text("완료된 동행 건이 없습니다.")
                                .font(.caption)
                                .foregroundColor(BaldongTheme.textSecondary)
                                .padding(.vertical, 12)
                        } else {
                            ForEach(completedOrders) { item in
                                let gross = BookingPricingEngine.guardOrderGrossWon(item)
                                let paidExtra = (item.extraFeeAmount > 0 && item.extraFeePaid) ? item.extraFeeAmount : 0
                                let net = BookingPricingEngine.guardOrderNetPayoutWon(item)
                                let fee = max(0, gross - net)
                                let extraHint = paidExtra > 0 ? " (추가금 +\(BaldongTheme.formatWon(paidExtra)) 포함)" : ""
                                VStack(alignment: .leading, spacing: 3) {
                                    HStack {
                                        Text("🐾 \(item.petName) · \(item.hospitalName)")
                                            .font(.caption.bold())
                                        Spacer()
                                        Text("+\(BaldongTheme.formatWon(net))")
                                            .font(.caption.bold())
                                            .foregroundColor(BaldongTheme.accentGreenDark)
                                    }
                                    Text("결제 \(BaldongTheme.formatWon(gross))\(extraHint) (수수료 -\(BaldongTheme.formatWon(fee))) · \(item.time)")
                                        .font(.caption2)
                                        .foregroundColor(BaldongTheme.textSecondary)
                                }
                                .padding(10)
                                .background(BaldongTheme.softCardBg)
                                .cornerRadius(10)
                            }
                        }
                    }
                    .baldongCard()
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("💰 가드 수익 정산")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
            .onAppear {
                if bankAccountInput.isEmpty {
                    bankAccountInput = defaultBankAccount
                }
            }
        }
    }

    private func statRow(_ label: String, _ value: String, _ color: Color) -> some View {
        HStack {
            Text(label)
                .font(.caption)
                .foregroundColor(BaldongTheme.textSecondary)
            Spacer()
            Text(value)
                .font(.subheadline.bold())
                .foregroundColor(color)
        }
    }
}

// MARK: - 가드 현장 초과 대기/거리 추가 요금 청구 시트 (SwiftUI 타입체커 안전 분리)
private struct GuardExtraFeePreset: Identifiable {
    let id: Int
    let amount: Int
    let buttonLabel: String
    let reason: String
}

private struct GuardExtraFeeRequestSheet: View {
    let order: BookingItem
    let initialAmountText: String
    let initialReasonText: String
    var overtimeMinutes: Int = 0
    let onSubmit: (_ amount: Int, _ reason: String) -> Void
    let onInvalidAmount: () -> Void
    @Environment(\.dismiss) private var dismiss

    @State private var amountText: String = ""
    @State private var reasonText: String = ""

    private let presets: [GuardExtraFeePreset] = [
        GuardExtraFeePreset(id: 3000, amount: 3000, buttonLabel: "+10분\n3,000원", reason: "병원 대기 초과 (+10분 연장)"),
        GuardExtraFeePreset(id: 8000, amount: 8000, buttonLabel: "+30분\n8,000원", reason: "병원 대기 초과 (+30분 연장)"),
        GuardExtraFeePreset(id: 16000, amount: 16000, buttonLabel: "+60분\n16,000원", reason: "병원 대기 초과 (+60분 연장)")
    ]

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 14) {
                Text("\(order.petName) · \(order.hospitalName)")
                    .font(.subheadline.bold())
                    .foregroundColor(BaldongTheme.textPrimary)
                Text("청구 즉시 보호자 앱으로 결제 요청 푸시 알림과 결제 버튼이 전송됩니다.")
                    .font(.caption)
                    .foregroundColor(BaldongTheme.textSecondary)

                if order.extraFeePaid {
                    HStack {
                        Text("✅ 이미 보호자 추가 요금(\(BaldongTheme.formatWon(order.extraFeeAmount))) 결제가 완료된 오더입니다. 중복 청구할 수 없습니다.")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.accentGreenDark)
                        Spacer()
                    }
                    .padding(10)
                    .background(BaldongTheme.softGreenBg)
                    .cornerRadius(9)
                    .overlay(RoundedRectangle(cornerRadius: 9).stroke(BaldongTheme.softGreenBorder, lineWidth: 1))
                }

                if overtimeMinutes > 0 {
                    let suggested = BookingPricingEngine.calculateExtraWaitingFee(overtimeMinutes: overtimeMinutes)
                    HStack {
                        Text("⏱️ 타이머 초과 +\(overtimeMinutes)분 자동 계산: \(BaldongTheme.formatWon(suggested))")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.accentRedDark)
                        Spacer()
                    }
                    .padding(9)
                    .background(BaldongTheme.softRedBg)
                    .cornerRadius(9)
                    .overlay(RoundedRectangle(cornerRadius: 9).stroke(BaldongTheme.softRedBorder, lineWidth: 1))
                }

                HStack(spacing: 8) {
                    ForEach(presets) { preset in
                        Button {
                            amountText = String(preset.amount)
                            reasonText = preset.reason
                        } label: {
                            Text(preset.buttonLabel)
                                .font(.caption2.bold())
                                .multilineTextAlignment(.center)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 8)
                                .background(BaldongTheme.softAmberBg)
                                .foregroundColor(BaldongTheme.accentAmber)
                                .cornerRadius(9)
                                .overlay(RoundedRectangle(cornerRadius: 9).stroke(BaldongTheme.softAmberBorder, lineWidth: 1))
                        }
                        .disabled(order.extraFeePaid)
                    }
                }

                VStack(alignment: .leading, spacing: 4) {
                    Text("청구 금액 (원)")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.textSecondary)
                    TextField("예: 8000", text: $amountText)
                        .keyboardType(.numberPad)
                        .disabled(order.extraFeePaid)
                        .padding(10)
                        .background(Color.white)
                        .cornerRadius(9)
                        .overlay(RoundedRectangle(cornerRadius: 9).stroke(BaldongTheme.border, lineWidth: 1))
                }

                VStack(alignment: .leading, spacing: 4) {
                    Text("청구 사유")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.textSecondary)
                    TextField("예: 병원 검사 지연으로 +30분 연장", text: $reasonText)
                        .disabled(order.extraFeePaid)
                        .padding(10)
                        .background(Color.white)
                        .cornerRadius(9)
                        .overlay(RoundedRectangle(cornerRadius: 9).stroke(BaldongTheme.border, lineWidth: 1))
                }

                Spacer()

                Button {
                    guard !order.extraFeePaid else { return }
                    let parsed = Int(amountText.filter { $0.isNumber }) ?? 0
                    guard parsed >= 1000 else {
                        onInvalidAmount()
                        return
                    }
                    let cleanReason = reasonText.trimmingCharacters(in: .whitespacesAndNewlines)
                    onSubmit(parsed, cleanReason.isEmpty ? "현장 초과 대기/거리 추가 정산" : cleanReason)
                } label: {
                    Text(order.extraFeePaid ? "✅ 이미 추가금 결제 완료됨" : "💳 보호자에게 추가금 청구 발송")
                        .font(.headline)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 14)
                        .background(order.extraFeePaid ? Color.gray : BaldongTheme.accentAmber)
                        .foregroundColor(.white)
                        .cornerRadius(12)
                }
                .disabled(order.extraFeePaid)
            }
            .padding(16)
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("💳 추가 요금 청구")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
            .onAppear {
                if amountText.isEmpty { amountText = initialAmountText }
                if reasonText.isEmpty { reasonText = initialReasonText }
            }
        }
    }
}

// MARK: - 🐾 2단계 픽업 안전 체크리스트 & 탑승 인증 사진 시트 (Android 1:1)
private struct GuardPickupHandoffSheet: View {
    let order: BookingItem
    let onConfirm: (_ checklist: String, _ note: String, _ pickupPhotoUri: String) -> Void
    @Environment(\.dismiss) private var dismiss

    private let checkItems: [String] = [
        "하네스·리드줄 / 이동장 이중 안전 고정 확인",
        "차량 전용 카시트·안전벨트 체결 및 실내 온도 적정",
        "아이 외관 컨디션 확인 (눈·코·보행 이상 없음)",
        "보호자 전달 물품(진료수첩·약·간식) 수령 완료"
    ]

    @State private var checkedIndices: Set<Int> = [0, 1, 2, 3]
    @State private var safetyNote: String = ""
    @State private var pickupPhotoUri: String = ""

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    Text("🐾 [\(order.petName)] 픽업 안전 점검 후 탑승 인증 사진을 등록하면 보호자에게 즉시 안심 알림이 발송됩니다.")
                        .font(.caption)
                        .foregroundColor(BaldongTheme.textSecondary)

                    VStack(alignment: .leading, spacing: 8) {
                        Text("✅ 픽업 필수 안전 체크리스트")
                            .font(.subheadline.bold())
                            .foregroundColor(BaldongTheme.textPrimary)

                        ForEach(Array(checkItems.enumerated()), id: \.offset) { idx, title in
                            let isChecked = checkedIndices.contains(idx)
                            Button {
                                if isChecked {
                                    checkedIndices.remove(idx)
                                } else {
                                    checkedIndices.insert(idx)
                                }
                            } label: {
                                HStack(spacing: 10) {
                                    Image(systemName: isChecked ? "checkmark.square.fill" : "square")
                                        .foregroundColor(isChecked ? BaldongTheme.accentGreen : BaldongTheme.border)
                                    Text(title)
                                        .font(.caption)
                                        .foregroundColor(BaldongTheme.textPrimary)
                                        .multilineTextAlignment(.leading)
                                    Spacer()
                                }
                                .padding(10)
                                .background(isChecked ? BaldongTheme.softGreenBg : Color.white)
                                .cornerRadius(9)
                                .overlay(RoundedRectangle(cornerRadius: 9).stroke(isChecked ? BaldongTheme.softGreenBorder : BaldongTheme.border, lineWidth: 1))
                            }
                            .buttonStyle(.plain)
                        }
                    }

                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Text("📸 아이 탑승 인증 사진 (보호자 리포트 전송)")
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.textPrimary)
                            Spacer()
                            BaldongPhotoPickerButton(
                                title: pickupPhotoUri.isEmpty ? "탑승 사진 촬영/선택" : "사진 변경",
                                maxDimension: 720,
                                maxCharLength: 48_000,
                                showCameraButton: true,
                                tintColor: BaldongTheme.accentGreen
                            ) { uri in
                                pickupPhotoUri = uri
                            }
                        }

                        if !pickupPhotoUri.isEmpty {
                            ZStack(alignment: .topTrailing) {
                                BaldongCloudImageView(uri: pickupPhotoUri, contentMode: .fill, cornerRadius: 10)
                                    .frame(height: 150)
                                    .frame(maxWidth: .infinity)
                                Button {
                                    pickupPhotoUri = ""
                                } label: {
                                    Image(systemName: "xmark.circle.fill")
                                        .foregroundColor(BaldongTheme.accentRed)
                                        .background(Circle().fill(Color.white))
                                }
                                .padding(6)
                            }
                        }
                    }
                    .baldongCard(borderColor: BaldongTheme.softGreenBorder)

                    VStack(alignment: .leading, spacing: 6) {
                        Text("📝 현장 특이사항 메모 (선택)")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.textPrimary)
                        TextField("예: 컨디션 양호, 이동장에 편안히 탑승 완료", text: $safetyNote)
                            .font(.caption)
                            .padding(10)
                            .background(Color.white)
                            .cornerRadius(9)
                            .overlay(RoundedRectangle(cornerRadius: 9).stroke(BaldongTheme.border, lineWidth: 1))
                    }

                    Button {
                        let summary = checkItems.enumerated()
                            .filter { checkedIndices.contains($0.offset) }
                            .map { "✓ \($0.element)" }
                            .joined(separator: " | ")
                        onConfirm(
                            summary,
                            safetyNote.trimmingCharacters(in: .whitespacesAndNewlines),
                            pickupPhotoUri
                        )
                        dismiss()
                    } label: {
                        Text("🐾 2단계 픽업 완료 · 병원 출발하기")
                            .font(.headline)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 14)
                            .background(checkedIndices.isEmpty ? Color.gray : BaldongTheme.accentGreen)
                            .foregroundColor(.white)
                            .cornerRadius(12)
                    }
                    .disabled(checkedIndices.isEmpty)
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("🐾 2단계 픽업 안전 점검")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
            .onAppear {
                if !order.pickupSafetyNote.isEmpty { safetyNote = order.pickupSafetyNote }
                if !order.pickupPhotoUri.isEmpty { pickupPhotoUri = order.pickupPhotoUri }
            }
        }
    }
}

// MARK: - ✅ 6단계 동행 완료 + 귀가 안심 인증 사진 + 바디캠 자동 종료 확인 시트 (Android 1:1)
private struct GuardStep6CompleteSheet: View {
    let order: BookingItem
    let onConfirmComplete: (_ returnPhotoUri: String) -> Void
    @Environment(\.dismiss) private var dismiss

    @State private var returnPhotoUri: String = ""

    private var hasActiveBodycam: Bool {
        !order.bodycamLiveUrl.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    Text("[\(order.petName) · \(order.hospitalName)] 안전 귀가 인계를 최종 확정합니다.")
                        .font(.subheadline.bold())
                        .foregroundColor(BaldongTheme.textPrimary)

                    if order.extraFeeAmount > 0 && !order.extraFeePaid {
                        VStack(alignment: .leading, spacing: 4) {
                            Text("⚠️ 미결제 추가 요금 안내 (\(BaldongTheme.formatWon(order.extraFeeAmount)))")
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.accentAmberDark)
                            Text("보호자 추가금 결제가 아직 완료되지 않았습니다. 보호자가 결제를 마쳐야 가드 정산 금액에 자동 반영됩니다.")
                                .font(.caption2)
                                .foregroundColor(BaldongTheme.textPrimary)
                        }
                        .padding(10)
                        .background(BaldongTheme.softAmberBg)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softAmberBorder, lineWidth: 1))
                    }

                    if hasActiveBodycam {
                        VStack(alignment: .leading, spacing: 4) {
                            Text("📹 바디캠 라이브 송출 자동 종료 안내")
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.accentRedDark)
                            Text("현재 이 오더에 바디캠 시청 링크가 연결되어 있습니다. 동행 완료 확정 시 보호자/관제실 라이브 상태가 자동으로 종료(OFF)되며, 방송 화면이 켜져 있다면 함께 종료해 주세요.")
                                .font(.caption2)
                                .foregroundColor(BaldongTheme.textPrimary)
                        }
                        .padding(10)
                        .background(BaldongTheme.softRedBg)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softRedBorder, lineWidth: 1))
                    }

                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Text("🏠 자택 귀가 안심 인증 사진 (권장)")
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.textPrimary)
                            Spacer()
                            BaldongPhotoPickerButton(
                                title: returnPhotoUri.isEmpty ? "귀가 사진 촬영/선택" : "사진 변경",
                                maxDimension: 720,
                                maxCharLength: 48_000,
                                showCameraButton: true,
                                tintColor: BaldongTheme.accentTeal
                            ) { uri in
                                returnPhotoUri = uri
                            }
                        }
                        if !returnPhotoUri.isEmpty {
                            ZStack(alignment: .topTrailing) {
                                BaldongCloudImageView(uri: returnPhotoUri, contentMode: .fill, cornerRadius: 10)
                                    .frame(height: 150)
                                    .frame(maxWidth: .infinity)
                                Button {
                                    returnPhotoUri = ""
                                } label: {
                                    Image(systemName: "xmark.circle.fill")
                                        .foregroundColor(BaldongTheme.accentRed)
                                        .background(Circle().fill(Color.white))
                                }
                                .padding(6)
                            }
                        } else {
                            Text("비대면 귀가 또는 보호자 인계 직후 사진을 남기면 보호자 [영수증·리포트]에 자동 보관됩니다.")
                                .font(.caption2)
                                .foregroundColor(BaldongTheme.textSecondary)
                        }
                    }
                    .baldongCard(borderColor: BaldongTheme.softGreenBorder)

                    Text("🔐 완료 즉시 등록된 세대 도어락 암호는 서버에서 영구 파기됩니다.")
                        .font(.caption2.bold())
                        .foregroundColor(BaldongTheme.accentSkyDark)

                    Button {
                        onConfirmComplete(returnPhotoUri)
                        dismiss()
                    } label: {
                        Text("✅ 6단계 안전 귀가 동행 완료 확정")
                            .font(.headline)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 14)
                            .background(BaldongTheme.accentTeal)
                            .foregroundColor(.white)
                            .cornerRadius(12)
                    }
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("✅ 동행 완료 최종 확인")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("취소") { dismiss() }
                }
            }
            .onAppear {
                if !order.returnPhotoUri.isEmpty { returnPhotoUri = order.returnPhotoUri }
            }
        }
    }
}

// MARK: - 📋 동물병원 접수 제시용 공식 대리진료 위임장 모달 (Android 1:1)
private struct GuardProxyCertificateSheet: View {
    let order: BookingItem
    let guardName: String
    let carPlate: String
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Text("📋 발자국동행 공식 대리진료 위임장")
                                .font(.headline)
                                .foregroundColor(Color(hex: 0x1E1B4B))
                            Spacer()
                            Text(order.proxyConsentAgreed ? "동의 완료" : "현장 확인")
                                .font(.caption2.bold())
                                .padding(.horizontal, 8)
                                .padding(.vertical, 4)
                                .background(order.proxyConsentAgreed ? BaldongTheme.softGreenBg : BaldongTheme.softAmberBg)
                                .foregroundColor(order.proxyConsentAgreed ? BaldongTheme.accentGreenDark : BaldongTheme.accentAmberDark)
                                .cornerRadius(8)
                        }
                        Text("동물병원 원무과·수의사 접수 시 본 화면을 제시해 주세요.")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)

                        Divider()

                        certRow("주문번호", order.id)
                        certRow("지정 병원", order.hospitalName)
                        certRow("반려동물", "\(order.petName) (\(order.species))")
                        certRow("위임인 (보호자)", "\(order.ownerName) · \(order.ownerPhone)")
                        certRow("수임인 (전담 가드)", "\(guardName) · \(carPlate)")
                        certRow(
                            "사전 승인 진료비 한도",
                            order.vetFeeApprovalLimit.isEmpty ? "보호자 유선/톡 확인 후 결제" : order.vetFeeApprovalLimit
                        )
                        certRow("예약 일시", order.time)
                    }
                    .baldongCard(borderColor: Color(hex: 0x4F46E5))

                    if !order.vetQuestions.isEmpty {
                        VStack(alignment: .leading, spacing: 6) {
                            Text("🩺 보호자 수의사 질문 메모")
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.textPrimary)
                            Text(order.vetQuestions)
                                .font(.caption)
                                .foregroundColor(BaldongTheme.textBody)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .baldongCard()
                    }

                    if !order.proxySignatureDataUrl.isEmpty {
                        VStack(alignment: .leading, spacing: 6) {
                            Text("✍️ 보호자 자필 전자서명")
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.textPrimary)
                            BaldongCloudImageView(uri: order.proxySignatureDataUrl, contentMode: .fit, cornerRadius: 8)
                                .frame(maxWidth: .infinity)
                                .frame(height: 110)
                                .background(Color.white)
                                .cornerRadius(8)
                                .overlay(RoundedRectangle(cornerRadius: 8).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .baldongCard()
                    }

                    Text("위 보호자는 반려동물 [\(order.petName)]의 병원 내원 접수, 진료 동행, 수의사 소견 청취 및 처방약 수령 절차를 발자국동행 전담 가드 [\(guardName)]에게 적법하게 위임하였음을 증명합니다.")
                        .font(.caption)
                        .foregroundColor(BaldongTheme.textSecondary)
                        .padding(12)
                        .background(BaldongTheme.softCardBg)
                        .cornerRadius(10)
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("📋 대리진료 위임장")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
        }
    }

    private func certRow(_ label: String, _ value: String) -> some View {
        HStack(alignment: .top) {
            Text(label)
                .font(.caption)
                .foregroundColor(BaldongTheme.textSecondary)
                .frame(width: 115, alignment: .leading)
            Text(value)
                .font(.caption.bold())
                .foregroundColor(BaldongTheme.textPrimary)
            Spacer()
        }
    }
}

// MARK: - 🧼 일일 출차 전 차량 안전·위생 4항목 점검 시트 (Android 1:1)
private struct GuardDailyVehicleChecklistSheet: View {
    let guardName: String
    let carPlate: String
    let initialChecked: Set<Int>
    let onSave: (Set<Int>) -> Void
    @Environment(\.dismiss) private var dismiss

    private let items: [(title: String, detail: String)] = [
        ("반려동물 전용 카시트·안전벨트 고정 점검", "급정거 시 흔들림 없이 2중 체결 상태 확인"),
        ("차량 실내 탈취·소독 및 배변패드 교체", "이전 탑승 흔적 제거 및 위생 매트 세팅"),
        ("응급처치 키트·예비 리드줄·이동장 구비", "돌발 상황 대비 예비 하네스·물티슈·식수 확인"),
        ("바디캠 배터리·충전기 및 실시간 GPS 준비", "충전 80% 이상 및 위치 권한 활성화 확인")
    ]

    @State private var checked: Set<Int> = []

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    Text("👨‍✈️ \(guardName) · \(carPlate)")
                        .font(.subheadline.bold())
                        .foregroundColor(BaldongTheme.textPrimary)
                    Text("매일 첫 운행 전 아래 4가지 안전·위생 항목을 점검해 주세요.")
                        .font(.caption)
                        .foregroundColor(BaldongTheme.textSecondary)

                    ForEach(Array(items.enumerated()), id: \.offset) { idx, item in
                        let isSel = checked.contains(idx)
                        Button {
                            if isSel { checked.remove(idx) } else { checked.insert(idx) }
                        } label: {
                            HStack(alignment: .top, spacing: 10) {
                                Image(systemName: isSel ? "checkmark.circle.fill" : "circle")
                                    .font(.title3)
                                    .foregroundColor(isSel ? BaldongTheme.accentGreen : BaldongTheme.border)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(item.title)
                                        .font(.subheadline.bold())
                                        .foregroundColor(BaldongTheme.textPrimary)
                                    Text(item.detail)
                                        .font(.caption)
                                        .foregroundColor(BaldongTheme.textSecondary)
                                }
                                Spacer()
                            }
                            .padding(12)
                            .background(isSel ? BaldongTheme.softGreenBg : Color.white)
                            .cornerRadius(11)
                            .overlay(RoundedRectangle(cornerRadius: 11).stroke(isSel ? BaldongTheme.accentGreen : BaldongTheme.border, lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                    }

                    Button {
                        checked = [0, 1, 2, 3]
                        onSave(checked)
                        dismiss()
                    } label: {
                        Text(checked.count >= 4 ? "✅ 출차 안전 점검 저장 (4/4)" : "✅ 전체 점검 완료하고 저장하기")
                            .font(.headline)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 14)
                            .background(BaldongTheme.accentGreen)
                            .foregroundColor(.white)
                            .cornerRadius(12)
                    }
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("🧼 출차 전 차량 안전 점검")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") {
                        onSave(checked)
                        dismiss()
                    }
                }
            }
            .onAppear {
                checked = initialChecked
            }
        }
    }
}
