import SwiftUI
import CoreLocation
import Combine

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

// MARK: - 전담 케어 가드 전용 운행 모드 (Android DriverScreen 2탭: 배차 오더 / 관제 지도 100% 동기화)
struct GuardModeView: View {
    @EnvironmentObject var store: BaldongAppStore
    @StateObject private var broadcaster = GuardLocationBroadcaster()

    @State private var selectedGuardTab: Int = 0 // 0: 📋 배차 오더, 1: 🗺️ 관제 지도
    @State private var selectedSlot: GuardSlot = .guard1
    @State private var guardName: String = "박찬헌 가드"
    @State private var carPlate: String = "발동 케어카 1호 (부산 38가 5394)"
    @State private var chatOrder: BookingItem? = nil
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

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                // ✅ Android 동일: 가드 2탭 전환 바 (배차 오더 / 관제 지도)
                Picker("가드 탭", selection: $selectedGuardTab) {
                    Text("📋 배차 오더 (\(activeOrders.count))").tag(0)
                    Text("🗺️ 실시간 관제 지도").tag(1)
                }
                .pickerStyle(.segmented)
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .background(BaldongTheme.background)

                if selectedGuardTab == 0 {
                    ScrollView {
                        VStack(spacing: 14) {
                            // 1. 가드 차량 선택 & 실시간 GPS 송출 컨트롤
                            gpsControlCard

                            // 2. 현장 응급 SOS 발신 카드
                            sosEmergencyCard

                            // 3. 실시간 배차 오더 목록
                            VStack(alignment: .leading, spacing: 10) {
                                HStack {
                                    Text("📋 실시간 배차 오더 (\(activeOrders.count)건)")
                                        .font(.headline)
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

    private var guardControlMapTab: some View {
        VStack(spacing: 0) {
            // 상단 다크 상태 바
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
                VStack(alignment: .leading, spacing: 2) {
                    Text("🚘 \(guardName)")
                        .font(.headline)
                        .foregroundColor(BaldongTheme.textPrimary)
                    Text(carPlate)
                        .font(.caption)
                        .foregroundColor(BaldongTheme.textSecondary)
                }
                Spacer()
                Text(broadcaster.isBroadcasting ? "🟢 LIVE 송출 중" : "⚪ 대기 중")
                    .font(.caption.bold())
                    .padding(.horizontal, 9)
                    .padding(.vertical, 5)
                    .background(broadcaster.isBroadcasting ? BaldongTheme.softGreenBg : BaldongTheme.softSlateBg)
                    .foregroundColor(broadcaster.isBroadcasting ? BaldongTheme.accentGreenDark : BaldongTheme.textSecondary)
                    .cornerRadius(10)
            }

            // 1·2·3호차 슬롯 선택
            Picker("차량 슬롯", selection: $selectedSlot) {
                ForEach(GuardSlot.allCases) { slot in
                    Text(slot.rawValue.uppercased()).tag(slot)
                }
            }
            .pickerStyle(.segmented)
            .onChange(of: selectedSlot) { newSlot in
                if store.loggedGuardProfile == nil {
                    guardName = newSlot.defaultGuardName
                    carPlate = newSlot.defaultCarPlate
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
                    .padding(.vertical, 13)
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

            HStack(spacing: 8) {
                Button {
                    PhoneDialHelper.dial(order.ownerPhone)
                } label: {
                    Text("📞 보호자 전화")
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
                    Text("💬 보호자 안심톡")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                        .background(BaldongTheme.accentSky)
                        .foregroundColor(.white)
                        .cornerRadius(9)
                }

                Button {
                    if let h = store.findHospital(named: order.hospitalName) {
                        mapCenterLat = h.lat
                        mapCenterLng = h.lng
                        mapZoomLevel = 14
                    }
                    selectedGuardTab = 1
                } label: {
                    Text("🗺️ 지도")
                        .font(.caption.bold())
                        .padding(.horizontal, 12)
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
}
