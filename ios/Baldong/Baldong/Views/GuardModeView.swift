import SwiftUI
import CoreLocation
import Combine
import UIKit

// MARK: - 가드 실시간 GPS 송출 매니저 (guard_live 1·2·3호차 동기화)
final class GuardLocationBroadcaster: NSObject, ObservableObject, CLLocationManagerDelegate {
    @Published var isBroadcasting: Bool = false
    @Published var lastLat: Double = 35.1576
    @Published var lastLng: Double = 129.0591
    @Published var lastUpdatedText: String = "미송출"

    private let manager = CLLocationManager()
    private var currentSlot: GuardSlot = .guard1
    private var guardName: String = "박찬헌 가드"
    private var carPlate: String = "발동 케어카 1호 (부산 38가 5394)"

    override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyBestForNavigation
        manager.distanceFilter = 15
    }

    func start(slot: GuardSlot, guardName: String, carPlate: String) {
        self.currentSlot = slot
        self.guardName = guardName
        self.carPlate = carPlate
        manager.requestWhenInUseAuthorization()
        manager.startUpdatingLocation()
        isBroadcasting = true
        publishNow(lat: lastLat, lng: lastLng, isOnline: true)
    }

    func stop() {
        manager.stopUpdatingLocation()
        isBroadcasting = false
        publishNow(lat: lastLat, lng: lastLng, isOnline: false)
    }

    private func publishNow(lat: Double, lng: Double, isOnline: Bool) {
        let f = DateFormatter()
        f.dateFormat = "HH:mm:ss"
        lastUpdatedText = isOnline ? "송출 중 (\(f.string(from: Date())))" : "운행 종료"
        FirebaseSyncService.shared.publishGuardGps(
            slot: currentSlot,
            guardName: guardName,
            carPlate: carPlate,
            lat: lat,
            lng: lng,
            isOnline: isOnline
        )
    }

    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard isBroadcasting, let loc = locations.last else { return }
        lastLat = loc.coordinate.latitude
        lastLng = loc.coordinate.longitude
        publishNow(lat: lastLat, lng: lastLng, isOnline: true)
    }

    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {}
}

// MARK: - 전담 케어 가드 전용 운행 모드 (Android GuardDashboardScreens.kt 1:1 완전 동기화)
struct GuardModeView: View {
    @EnvironmentObject var store: BaldongAppStore
    @StateObject private var broadcaster = GuardLocationBroadcaster()

    @State private var selectedGuardTab: Int = 0 // 0: 📋 배차 오더, 1: 🗺️ 관제 지도
    @State private var isOnDuty: Bool = true
    @State private var selectedSlot: GuardSlot = .guard1
    @State private var guardName: String = "박찬헌 가드"
    @State private var carPlate: String = "발동 케어카 1호 (부산 38가 5394)"

    @State private var chatOrder: BookingItem? = nil
    @State private var quickNotifyOrder: BookingItem? = nil
    @State private var showEarningsSheet: Bool = false
    @State private var showCompletedHistory: Bool = false
    @State private var showSosConfirm: Bool = false
    @State private var sosReason: String = "현장 긴급 지원 요청 (응급/교통)"
    @State private var showLogoutConfirm: Bool = false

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

    private var activeOrders: [BookingItem] {
        store.orders.filter { !$0.isCompleted && !$0.isCancelled }
    }

    private var completedOrders: [BookingItem] {
        store.orders.filter { $0.isCompleted && !$0.isCancelled }
    }

    private var totalGrossWon: Int {
        completedOrders.reduce(0) { acc, item in
            let digits = item.estimatedPrice.filter { $0.isNumber }
            return acc + (Int(digits) ?? 33000)
        }
    }

    private var netEarningsWon: Int {
        if let overrideVal = store.loggedGuardProfile?.netEarningsOverride, overrideVal > 0 {
            return overrideVal
        }
        return Int(Double(totalGrossWon) * 0.8)
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                // ✅ Android GuardDashboardScreens.kt 동일: 2탭 커스텀 전환 바 (배차 오더 / 관제 지도)
                HStack(spacing: 8) {
                    guardTabButton(index: 0, title: "📋 배차 오더 (\(activeOrders.count))")
                    guardTabButton(index: 1, title: "🗺️ 실시간 관제 지도")
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .background(BaldongTheme.background)

                if selectedGuardTab == 0 {
                    ScrollView {
                        VStack(spacing: 12) {
                            // 1. 출근/퇴근 근무 상태 + 정산 수익 요약 카드 (Android GuardEarnings 요약 1:1)
                            dutyAndEarningsCard

                            // 2. 가드 차량 슬롯 & 실시간 GPS 송출 컨트롤
                            gpsControlCard

                            // 3. 현장 응급 SOS 발신 카드
                            sosEmergencyCard

                            // 4. 실시간 배차 오더 목록
                            VStack(alignment: .leading, spacing: 10) {
                                HStack {
                                    Text("📋 실시간 배차 오더 (\(activeOrders.count)건)")
                                        .font(.system(size: 15, weight: .bold))
                                        .foregroundColor(BaldongTheme.textPrimary)
                                    Spacer()
                                    Text("gate96 실시간 연동")
                                        .font(.caption2.bold())
                                        .foregroundColor(BaldongTheme.accentTealDark)
                                }

                                if activeOrders.isEmpty {
                                    Text("현재 대기/진행 중인 동행 오더가 없습니다.")
                                        .font(.caption)
                                        .foregroundColor(BaldongTheme.textSecondary)
                                        .frame(maxWidth: .infinity)
                                        .padding(.vertical, 24)
                                        .baldongCard()
                                } else {
                                    ForEach(activeOrders) { order in
                                        guardOrderCard(order)
                                    }
                                }
                            }

                            // 5. 완료 오더 이력 접기/펼치기
                            if !completedOrders.isEmpty {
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
                        }
                        .padding(14)
                    }
                    .background(BaldongTheme.background.ignoresSafeArea())
                } else {
                    // ✅ Android GuardDashboardScreens.kt 동일: 한국어 Leaflet 실시간 관제 지도 탭
                    guardControlMapTab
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
                    Button("로그아웃") {
                        showLogoutConfirm = true
                    }
                    .foregroundColor(BaldongTheme.accentRed)
                }
            }
            .onAppear {
                if let g = store.loggedGuardProfile {
                    guardName = g.name
                    carPlate = g.vehicleLabel
                    if g.id == "guard2" { selectedSlot = .guard2 }
                    else if g.id == "guard3" { selectedSlot = .guard3 }
                    else { selectedSlot = .guard1 }
                }
                mapCenterLat = broadcaster.lastLat
                mapCenterLng = broadcaster.lastLng
            }
            .onDisappear {
                if broadcaster.isBroadcasting {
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
            .sheet(isPresented: $showEarningsSheet) {
                GuardEarningsSheet(
                    guardName: guardName,
                    carPlate: carPlate,
                    completedOrders: completedOrders,
                    totalGrossWon: totalGrossWon,
                    netEarningsWon: netEarningsWon
                )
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
                        store.showToast(ok ? "🚨 대표자 관제실로 SOS 긴급 경보가 전송되었습니다!" : "로컬 SOS 기록됨 (네트워크 확인)")
                    }
                }
            } message: {
                Text("대표자 관제실(Admin)과 gate96으로 현재 위치와 함께 SOS 긴급 경보를 발신합니다.")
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
                    isOnDuty.toggle()
                    if isOnDuty && !broadcaster.isBroadcasting {
                        broadcaster.start(slot: selectedSlot, guardName: guardName, carPlate: carPlate)
                    } else if !isOnDuty && broadcaster.isBroadcasting {
                        broadcaster.stop()
                    }
                    store.showToast(isOnDuty ? "🟢 출근 처리 및 GPS 관제가 시작되었습니다." : "⚪ 퇴근(휴식) 상태로 전환되었습니다.")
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
                    } else {
                        broadcaster.start(slot: selectedSlot, guardName: guardName, carPlate: carPlate)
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

            Text("GPS 상태: \(broadcaster.lastUpdatedText) (\(String(format: "%.4f", broadcaster.lastLat)), \(String(format: "%.4f", broadcaster.lastLng)))")
                .font(.caption2.monospaced())
                .foregroundColor(BaldongTheme.textSecondary)

            Button {
                if broadcaster.isBroadcasting {
                    broadcaster.stop()
                    store.showToast("⏸️ GPS 위치 송출이 종료되었습니다.")
                } else {
                    broadcaster.start(slot: selectedSlot, guardName: guardName, carPlate: carPlate)
                    store.showToast("🟢 실시간 가드 GPS 송출을 시작했습니다.")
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

            // 보호자 통화 / 안심톡 / 퀵알림 / 내비 길안내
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
                    openNavigationToHospital(order.hospitalName)
                } label: {
                    Text("🧭 길안내")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                        .background(BaldongTheme.accentTeal)
                        .foregroundColor(.white)
                        .cornerRadius(9)
                }
            }

            // 6단계 운행 상태 전환 버튼 그리드
            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible()), GridItem(.flexible())], spacing: 6) {
                ForEach(progressionSteps, id: \.label) { step in
                    Button {
                        store.updateOrderAsGuard(
                            order: order,
                            newStatus: step.status,
                            dispatchStatus: step.dispatch,
                            guardName: guardName,
                            vehicleInfo: carPlate,
                            isCompleted: step.done
                        )
                        store.showToast("[\(order.petName)] → \(step.status)")
                    } label: {
                        Text(step.label)
                            .font(.system(size: 11, weight: .bold))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 8)
                            .background(step.done ? BaldongTheme.accentTeal : BaldongTheme.softSlateBg)
                            .foregroundColor(step.done ? .white : BaldongTheme.textPrimary)
                            .cornerRadius(8)
                    }
                }
            }
        }
        .baldongCard()
    }

    private func openNavigationToHospital(_ hospitalName: String) {
        if let h = store.findHospital(named: hospitalName) {
            let kakaoUrlStr = "kakaomap://route?ep=\(h.lat),\(h.lng)&by=CAR"
            let appleUrlStr = "http://maps.apple.com/?daddr=\(h.lat),\(h.lng)&dirflg=d"
            if let kUrl = URL(string: kakaoUrlStr), UIApplication.shared.canOpenURL(kUrl) {
                UIApplication.shared.open(kUrl)
            } else if let aUrl = URL(string: appleUrlStr) {
                UIApplication.shared.open(aUrl)
            }
        } else {
            selectedGuardTab = 1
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

// MARK: - 가드 정산/수익 대시보드 시트 (Android GuardEarningsDialog 1:1)
private struct GuardEarningsSheet: View {
    let guardName: String
    let carPlate: String
    let completedOrders: [BookingItem]
    let totalGrossWon: Int
    let netEarningsWon: Int
    @Environment(\.dismiss) private var dismiss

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
                        statRow("플랫폼 운영 수수료 (20%)", "-\(BaldongTheme.formatWon(Int(Double(totalGrossWon) * 0.2)))", BaldongTheme.accentRed)
                        Divider()
                        statRow("가드 최종 정산 예상액 (80%)", BaldongTheme.formatWon(netEarningsWon), BaldongTheme.accentAmber)
                    }
                    .baldongCard(borderColor: BaldongTheme.accentAmber)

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
                                let gross = Int(item.estimatedPrice.filter { $0.isNumber }) ?? 33000
                                let fee = Int(Double(gross) * 0.2)
                                VStack(alignment: .leading, spacing: 3) {
                                    HStack {
                                        Text("🐾 \(item.petName) · \(item.hospitalName)")
                                            .font(.caption.bold())
                                        Spacer()
                                        Text("+\(BaldongTheme.formatWon(gross - fee))")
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
