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

    func switchSlot(_ slot: GuardSlot, guardName: String, carPlate: String, activeTokens: [String]) {
        let wasBroadcasting = isBroadcasting
        if wasBroadcasting && currentSlot != slot {
            publishNow(lat: lastLat, lng: lastLng, isOnline: false)
        }
        self.currentSlot = slot
        self.guardName = guardName
        self.carPlate = carPlate
        self.activeTokens = activeTokens
        if wasBroadcasting && authorizationWarning == nil {
            lastPublishDate = Date()
            publishNow(lat: lastLat, lng: lastLng, isOnline: true)
        }
    }

    @discardableResult
    func start(slot: GuardSlot, guardName: String, carPlate: String, activeTokens: [String] = []) -> Bool {
        self.currentSlot = slot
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
    @State private var extraFeeOrderTarget: BookingItem? = nil
    @State private var extraFeeAmountText: String = "7000"
    @State private var extraFeeReasonText: String = "병원 대기 30분 초과 (+30분 연장)"
    @State private var showDistrictPicker: Bool = false
    @State private var rejectOrderTarget: BookingItem? = nil
    @State private var completeOrderTarget: BookingItem? = nil
    @State private var showEarningsSheet: Bool = false
    @State private var showBodycamBroadcaster: Bool = false
    @State private var showCompletedHistory: Bool = false
    @State private var showSosConfirm: Bool = false
    @State private var sosReason: String = "현장 긴급 지원 요청 (응급/교통)"
    @State private var showLogoutConfirm: Bool = false
    @State private var seenOrderIds: Set<String>? = nil
    @State private var newlyArrivedOrderBanner: BookingItem? = nil
    @State private var isRefreshingOrders: Bool = false
    @State private var didInitializeGuardMode: Bool = false
    @State private var unlockedDoorlockMap: [String: String] = [:]
    @State private var loadingDoorlockOrderId: String? = nil

    @State private var mapCenterLat: Double = 35.1576
    @State private var mapCenterLng: Double = 129.0591
    @State private var mapZoomLevel: Int = 13

    private let progressionSteps: [(label: String, status: String, dispatch: String, done: Bool)] = [
        ("1. 배차 수락", "배차 확정 (출발 준비)", "ACCEPTED", false),
        ("2. 픽업 출발", "픽업 장소로 이동 중 🚘", "ACCEPTED", false),
        ("3. 아이 픽업", "아이 안전 픽업 완료 🐾", "ACCEPTED", false),
        ("4. 병원 도착", "병원 도착 · 진료 진행 중 🏥", "ACCEPTED", false),
        ("5. 귀가 출발", "진료 완료 · 안전 귀가 중 🏠", "ACCEPTED", false),
        ("6. 동행 완료", "안전 귀가 완료 ✅", "COMPLETED", true)
    ]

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
            order.dispatchStatus.uppercased() != "ACCEPTED"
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
        completedOrders.filter { !$0.isSettled }
    }

    private var totalGrossWon: Int {
        unsettledCompletedOrders.reduce(0) { acc, item in
            let paidWon = BookingPricingEngine.parseWonAmount(from: item.estimatedPrice, fallback: 33_000)
            return acc + paidWon
        }
    }

    private var netEarningsWon: Int {
        if let overrideVal = store.loggedGuardProfile?.netEarningsOverride, overrideVal > 0 {
            return overrideVal
        }
        return Int(Double(totalGrossWon) * 0.85)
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
            .onDisappear {
                // fullScreenCover(바디캠 송출) 등 하위 모달 열림 시에는 운행 GPS를 끊지 않고,
                // 가드 모드 화면을 실제로 벗어날 때(로그아웃/화면전환)만 GPS 송출을 중지합니다.
                if store.currentScreen != .driver && broadcaster.isBroadcasting {
                    broadcaster.stop()
                }
            }
            .sheet(item: $chatOrder) { order in
                OrderChatSheet(order: order, isDriver: true, senderName: guardName)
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
                    store.showToast("🩺 [\(order.petName)] 진료 리포트 및 사진(\((receiptPhotos.count + rxPhotos.count))장)이 보호자 앱에 저장되었습니다!")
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
                    onSubmitSettlement: { bankAccount in
                        let ids = unsettledCompletedOrders.map { $0.id }
                        guard !ids.isEmpty else { return }
                        let requestedNet = netEarningsWon
                        FirebaseSyncService.shared.submitSettlementRequest(
                            guardName: guardName,
                            bankAccount: bankAccount,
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
                                        : "💰 정산 신청이 기록되었습니다 (클라우드 연결을 확인해 주세요)."
                                )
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
                    onSubmit: { amount, reason in
                        store.requestExtraFeeAsGuard(order: target, amount: amount, reason: reason)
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
                    store.showToast("📹 바디캠 시청 링크가 배차 오더에 자동 반영되었습니다!")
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
            .alert("동행 완료 처리 확인", isPresented: Binding(
                get: { completeOrderTarget != nil },
                set: { if !$0 { completeOrderTarget = nil } }
            )) {
                Button("취소", role: .cancel) { completeOrderTarget = nil }
                Button("동행 완료 확정", role: .none) {
                    if let target = completeOrderTarget {
                        store.updateOrderAsGuard(
                            order: target,
                            newStatus: "안전 귀가 완료 ✅",
                            dispatchStatus: "COMPLETED",
                            guardName: guardName,
                            vehicleInfo: carPlate,
                            isCompleted: true
                        )
                        broadcaster.updateActiveTokens(myActiveTrackingTokens)
                        store.showToast("[\(target.petName)] → 안전 귀가 완료 ✅")
                    }
                    completeOrderTarget = nil
                }
            } message: {
                if let target = completeOrderTarget {
                    Text("[\(target.petName) · \(target.hospitalName)] 동행을 완료 처리하시겠습니까? 완료 후 진행 목록에서 종료 이력으로 이동합니다.")
                }
            }
            .alert("가드 모드 로그아웃", isPresented: $showLogoutConfirm) {
                Button("취소", role: .cancel) {}
                Button("로그아웃", role: .destructive) {
                    broadcaster.stop()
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
        }
        mapCenterLat = broadcaster.lastLat
        mapCenterLng = broadcaster.lastLng
        if isOnDuty && !broadcaster.isBroadcasting {
            isOnDuty = broadcaster.start(
                slot: selectedSlot,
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
                    orderFilter = 2
                    store.updateOrderAsGuard(
                        order: fresh,
                        newStatus: "배차 확정 (\(guardName) 수락)",
                        dispatchStatus: "ACCEPTED",
                        guardName: guardName,
                        vehicleInfo: carPlate,
                        isCompleted: false
                    )
                    broadcaster.updateActiveTokens(myActiveTrackingTokens)
                    withAnimation { newlyArrivedOrderBanner = nil }
                    store.showToast("✅ [\(fresh.petName)] 배차를 수락했습니다!")
                } label: {
                    Text("✅ 즉시 배차 수락")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(BaldongTheme.accentRed)
                        .foregroundColor(.white)
                        .cornerRadius(8)
                }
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
                        let started = broadcaster.start(slot: selectedSlot, guardName: guardName, carPlate: carPlate, activeTokens: myActiveTrackingTokens)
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
                        Text("예상 정산 순수익 (85%) ➔")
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
                        let started = broadcaster.start(slot: selectedSlot, guardName: guardName, carPlate: carPlate, activeTokens: myActiveTrackingTokens)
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

            HStack(spacing: 6) {
                ForEach(GuardSlot.allCases) { slot in
                    let sel = (selectedSlot == slot)
                    Button {
                        selectedSlot = slot
                        if store.loggedGuardProfile == nil {
                            guardName = slot.defaultGuardName
                            carPlate = slot.defaultCarPlate
                        }
                        broadcaster.switchSlot(slot, guardName: guardName, carPlate: carPlate, activeTokens: myActiveTrackingTokens)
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
                    let started = broadcaster.start(slot: selectedSlot, guardName: guardName, carPlate: carPlate, activeTokens: myActiveTrackingTokens)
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
        VStack(alignment: .leading, spacing: 10) {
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

            if !order.symptomNote.isEmpty {
                Text("📝 메모: \(order.symptomNote)")
                    .font(.caption)
                    .foregroundColor(BaldongTheme.accentAmberDark)
                    .padding(8)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(BaldongTheme.softAmberBg)
                    .cornerRadius(8)
            }

            // 보호자 통화 / 안심톡 / 퀵알림 / 진료리포트
            HStack(spacing: 6) {
                Button {
                    PhoneDialHelper.dial(order.ownerPhone)
                } label: {
                    Text("📞 통화")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                        .background(BaldongTheme.accentGreen)
                        .foregroundColor(.white)
                        .cornerRadius(9)
                }

                Button {
                    chatOrder = order
                } label: {
                    Text("💬 톡")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                        .background(BaldongTheme.accentSky)
                        .foregroundColor(.white)
                        .cornerRadius(9)
                }

                Button {
                    quickNotifyOrder = order
                } label: {
                    Text("🔔 퀵알림")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                        .background(BaldongTheme.accentAmber)
                        .foregroundColor(.white)
                        .cornerRadius(9)
                }

                Button {
                    reportOrder = order
                } label: {
                    Text("🩺 리포트")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                        .background(Color(hex: 0x4F46E5))
                        .foregroundColor(.white)
                        .cornerRadius(9)
                }
            }

            if isAssignedToMe(order) {
                let hasDoorlockContext = order.doorlockLiabilityAgreed ||
                    order.symptomNote.contains("도어락") ||
                    order.symptomNote.contains("암호") ||
                    order.symptomNote.contains("비번")
                HStack(spacing: 6) {
                    Button {
                        extraFeeAmountText = order.extraFeeAmount > 0 ? String(order.extraFeeAmount) : "7000"
                        extraFeeReasonText = order.extraFeeReason.isEmpty ? "병원 대기 30분 초과 (+30분 연장)" : order.extraFeeReason
                        extraFeeOrderTarget = order
                    } label: {
                        Text("💳 추가 요금 청구")
                            .font(.caption.bold())
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 8)
                            .background(BaldongTheme.softAmberBg)
                            .foregroundColor(BaldongTheme.accentAmberDark)
                            .cornerRadius(9)
                            .overlay(RoundedRectangle(cornerRadius: 9).stroke(BaldongTheme.softAmberBorder, lineWidth: 1))
                    }

                    if hasDoorlockContext {
                        Button {
                            loadingDoorlockOrderId = order.id
                            FirebaseSyncService.shared.decryptOrderDoorlock(orderId: order.id) { ok, plaintext in
                                loadingDoorlockOrderId = nil
                                if ok && !plaintext.isEmpty {
                                    unlockedDoorlockMap[order.id] = plaintext
                                    store.showToast("🔓 서버 도어락 복호화가 완료되었습니다. (열람 감사 로그 기록)")
                                } else if ok {
                                    unlockedDoorlockMap[order.id] = "보호자 직접 인계 또는 메모 참조"
                                    store.showToast("ℹ️ 별도 암호화 도어락이 등록되지 않은 오더입니다.")
                                } else if !order.doorlockPurged,
                                          !order.encryptedDoorlock.isEmpty {
                                    let localPlain = DoorlockSecurityHelper.decrypt(order.encryptedDoorlock)
                                    if !localPlain.isEmpty {
                                        unlockedDoorlockMap[order.id] = localPlain
                                        store.showToast("🔓 로컬 안전 복호화로 도어락 정보를 확인했습니다.")
                                    } else {
                                        store.showToast("⚠️ 서버 도어락 복호화에 실패했습니다. 보호자 안심톡을 확인해 주세요.")
                                    }
                                } else {
                                    store.showToast("⚠️ 서버 도어락 복호화에 실패했습니다. 보호자 안심톡을 확인해 주세요.")
                                }
                            }
                        } label: {
                            Text(loadingDoorlockOrderId == order.id ? "⏳ 복호화 중..." : "🔓 도어락 열람")
                                .font(.caption.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 8)
                                .background(BaldongTheme.softSkyBg)
                                .foregroundColor(BaldongTheme.accentSkyDark)
                                .cornerRadius(9)
                                .overlay(RoundedRectangle(cornerRadius: 9).stroke(BaldongTheme.softSkyBorder, lineWidth: 1))
                        }
                        .disabled(loadingDoorlockOrderId == order.id)
                    }
                }

                if let decrypted = unlockedDoorlockMap[order.id], !decrypted.isEmpty {
                    Text("🔑 복호화된 세대 출입 정보: \(decrypted)")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.accentAmberDark)
                        .padding(8)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(BaldongTheme.softAmberBg)
                        .cornerRadius(8)
                        .overlay(RoundedRectangle(cornerRadius: 8).stroke(BaldongTheme.softAmberBorder, lineWidth: 1))
                }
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

            // 픽업지 / 병원 길안내 (카카오맵 → 티맵 → 네이버지도 → 애플지도 자동 연동) + 배차 거절
            HStack(spacing: 6) {
                Button {
                    openNavigationToAddress(order.pickupAddress)
                } label: {
                    Text("🧭 픽업지 길안내")
                        .font(.caption2.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(BaldongTheme.softSkyBg)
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
                        .background(BaldongTheme.softGreenBg)
                        .foregroundColor(BaldongTheme.accentGreenDark)
                        .cornerRadius(8)
                        .overlay(RoundedRectangle(cornerRadius: 8).stroke(BaldongTheme.softGreenBorder, lineWidth: 1))
                }

                if order.dispatchStatus.uppercased() != "ACCEPTED" {
                    Button {
                        rejectOrderTarget = order
                    } label: {
                        Text("❌ 거절")
                            .font(.caption2.bold())
                            .padding(.horizontal, 10)
                            .padding(.vertical, 8)
                            .background(BaldongTheme.softRedBg)
                            .foregroundColor(BaldongTheme.accentRed)
                            .cornerRadius(8)
                            .overlay(RoundedRectangle(cornerRadius: 8).stroke(BaldongTheme.softRedBorder, lineWidth: 1))
                    }
                }
            }

            // 6단계 운행 상태 전환 버튼 그리드
            let lockedByOther = isAssignedToOtherGuard(order)
            if lockedByOther {
                Text("🔒 \(order.assignedGuardName)님이 배차 진행 중인 오더입니다.")
                    .font(.caption2.bold())
                    .foregroundColor(BaldongTheme.accentAmberDark)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 6)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(BaldongTheme.softAmberBg)
                    .cornerRadius(8)
            }
            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible()), GridItem(.flexible())], spacing: 6) {
                ForEach(progressionSteps, id: \.label) { step in
                    Button {
                        if lockedByOther {
                            store.showToast("⚠️ 이미 \(order.assignedGuardName)님이 배차한 오더입니다.")
                            return
                        }
                        if step.done {
                            completeOrderTarget = order
                            return
                        }
                        store.updateOrderAsGuard(
                            order: order,
                            newStatus: step.status,
                            dispatchStatus: step.dispatch,
                            guardName: guardName,
                            vehicleInfo: carPlate,
                            isCompleted: false
                        )
                        broadcaster.updateActiveTokens(myActiveTrackingTokens)
                        store.showToast("[\(order.petName)] → \(step.status)")
                    } label: {
                        Text(step.label)
                            .font(.system(size: 11, weight: .bold))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 8)
                            .background(lockedByOther ? Color.gray.opacity(0.25) : (step.done ? BaldongTheme.accentTeal : BaldongTheme.softSlateBg))
                            .foregroundColor(lockedByOther ? BaldongTheme.textSecondary : (step.done ? .white : BaldongTheme.textPrimary))
                            .cornerRadius(8)
                    }
                    .disabled(lockedByOther)
                }
            }
        }
        .baldongCard()
    }

    private func openNavigationToHospital(_ hospitalName: String) {
        if let h = store.findHospital(named: hospitalName) {
            let encName = h.name.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? "Hospital"
            let candidates = [
                "kakaomap://route?ep=\(h.lat),\(h.lng)&by=CAR",
                "tmap://route?goalname=\(encName)&goalx=\(h.lng)&goaly=\(h.lat)",
                "nmap://route/car?dlat=\(h.lat)&dlng=\(h.lng)&dname=\(encName)&appname=com.baldong.app",
                "http://maps.apple.com/?daddr=\(h.lat),\(h.lng)&dirflg=d"
            ]
            for urlStr in candidates {
                if let url = URL(string: urlStr), UIApplication.shared.canOpenURL(url) {
                    UIApplication.shared.open(url)
                    return
                }
            }
            if let fallback = URL(string: "http://maps.apple.com/?daddr=\(h.lat),\(h.lng)&dirflg=d") {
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
            "http://maps.apple.com/?daddr=\(enc)&dirflg=d"
        ]
        for urlStr in candidates {
            if let url = URL(string: urlStr), UIApplication.shared.canOpenURL(url) {
                UIApplication.shared.open(url)
                return
            }
        }
        if let fallback = URL(string: "http://maps.apple.com/?daddr=\(enc)&dirflg=d") {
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
    let onSubmitSettlement: (String) -> Void
    @Environment(\.dismiss) private var dismiss

    @State private var bankAccountInput: String = ""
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
                        statRow("플랫폼 운영 수수료 (15%)", "-\(BaldongTheme.formatWon(max(0, totalGrossWon - netEarningsWon)))", BaldongTheme.accentRed)
                        Divider()
                        statRow("가드 최종 정산 예상액 (85%)", BaldongTheme.formatWon(netEarningsWon), BaldongTheme.accentAmber)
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
                            guard !cleanBank.isEmpty else { return }
                            settlementSubmitted = true
                            onSubmitSettlement(cleanBank)
                        } label: {
                            Text(settlementSubmitted ? "✅ 주간 정산 신청 완료" : "💰 \(BaldongTheme.formatWon(netEarningsWon)) 주간 정산 신청")
                                .font(.subheadline.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                                .background((settlementSubmitted || netEarningsWon <= 0 || bankAccountInput.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty) ? Color.gray : BaldongTheme.accentAmber)
                                .foregroundColor(.white)
                                .cornerRadius(10)
                        }
                        .disabled(settlementSubmitted || netEarningsWon <= 0 || bankAccountInput.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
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
                                let paidWon = BookingPricingEngine.parseWonAmount(from: item.estimatedPrice, fallback: 33_000)
                                let gross = paidWon
                                let net = Int(Double(gross) * 0.85)
                                let fee = max(0, gross - net)
                                VStack(alignment: .leading, spacing: 3) {
                                    HStack {
                                        Text("🐾 \(item.petName) · \(item.hospitalName)")
                                            .font(.caption.bold())
                                        Spacer()
                                        Text("+\(BaldongTheme.formatWon(net))")
                                            .font(.caption.bold())
                                            .foregroundColor(BaldongTheme.accentGreenDark)
                                    }
                                    Text("결제 \(BaldongTheme.formatWon(gross)) (수수료 -\(BaldongTheme.formatWon(fee))) · \(item.time)")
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
    let onSubmit: (_ amount: Int, _ reason: String) -> Void
    let onInvalidAmount: () -> Void
    @Environment(\.dismiss) private var dismiss

    @State private var amountText: String = ""
    @State private var reasonText: String = ""

    private let presets: [GuardExtraFeePreset] = [
        GuardExtraFeePreset(id: 2800, amount: 2800, buttonLabel: "+10분\n2,800원", reason: "병원 대기 초과 (+10분 연장)"),
        GuardExtraFeePreset(id: 7000, amount: 7000, buttonLabel: "+30분\n7,000원", reason: "병원 대기 초과 (+30분 연장)"),
        GuardExtraFeePreset(id: 14000, amount: 14000, buttonLabel: "+60분\n14,000원", reason: "병원 대기 초과 (+60분 연장)")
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
                    }
                }

                VStack(alignment: .leading, spacing: 4) {
                    Text("청구 금액 (원)")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.textSecondary)
                    TextField("예: 7000", text: $amountText)
                        .keyboardType(.numberPad)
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
                        .padding(10)
                        .background(Color.white)
                        .cornerRadius(9)
                        .overlay(RoundedRectangle(cornerRadius: 9).stroke(BaldongTheme.border, lineWidth: 1))
                }

                Spacer()

                Button {
                    let parsed = Int(amountText.filter { $0.isNumber }) ?? 0
                    guard parsed >= 1000 else {
                        onInvalidAmount()
                        return
                    }
                    let cleanReason = reasonText.trimmingCharacters(in: .whitespacesAndNewlines)
                    onSubmit(parsed, cleanReason.isEmpty ? "현장 초과 대기/거리 추가 정산" : cleanReason)
                } label: {
                    Text("💳 보호자에게 추가금 청구 발송")
                        .font(.headline)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 14)
                        .background(BaldongTheme.accentAmber)
                        .foregroundColor(.white)
                        .cornerRadius(12)
                }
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
