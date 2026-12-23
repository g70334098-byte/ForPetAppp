import SwiftUI

// MARK: - 대표자 전용 실시간 통합 관제 대시보드 (Android AdminDashboardScreen 100% 동기화)
struct AdminDashboardView: View {
    @EnvironmentObject var store: BaldongAppStore

    @State private var selectedTab: Int = 0 // 0: 전체 오더, 1: 실시간 가드, 2: SOS 경보
    @State private var showLogoutConfirm: Bool = false
    @State private var cancelOrderTarget: BookingItem? = nil

    private var activeOrdersCount: Int {
        store.orders.filter { !$0.isCompleted && !$0.isCancelled }.count
    }

    private var completedOrdersCount: Int {
        store.orders.filter { $0.isCompleted && !$0.isCancelled }.count
    }

    private var onlineGuardsCount: Int {
        store.liveGuards.filter { $0.isOnline }.count
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 14) {
                    // 1. 대표자 인사 & 실시간 KPI 3카드
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            BaldongLogoView(size: 36)
                            VStack(alignment: .leading, spacing: 2) {
                                Text("👑 \(store.currentAdminName) 관제실")
                                    .font(.headline)
                                    .foregroundColor(BaldongTheme.textPrimary)
                                Text(store.cloudStatusText)
                                    .font(.caption2)
                                    .foregroundColor(BaldongTheme.textSecondary)
                            }
                            Spacer()
                        }

                        HStack(spacing: 8) {
                            kpiBox("진행 오더", "\(activeOrdersCount)건", BaldongTheme.accentSky)
                            kpiBox("운행 가드", "\(onlineGuardsCount)대", BaldongTheme.accentTeal)
                            kpiBox("SOS 경보", "\(store.sosAlerts.count)건", BaldongTheme.accentRed)
                        }
                    }
                    .baldongCard(borderColor: BaldongTheme.accentSky)

                    // 2. 탭 선택기 (Android 스타일 3탭 버튼)
                    HStack(spacing: 6) {
                        adminTabBtn(0, "📋 오더 (\(store.orders.count))")
                        adminTabBtn(1, "🚘 가드 (\(store.liveGuards.count))")
                        adminTabBtn(2, "🚨 SOS (\(store.sosAlerts.count))")
                    }

                    if selectedTab == 0 {
                        ordersSection
                    } else if selectedTab == 1 {
                        liveGuardsSection
                    } else {
                        sosAlertsSection
                    }
                }
                .padding(14)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("👑 발자국동행 Admin")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("로그아웃") {
                        showLogoutConfirm = true
                    }
                    .foregroundColor(BaldongTheme.accentRed)
                }
            }
            .alert("관제실 로그아웃", isPresented: $showLogoutConfirm) {
                Button("취소", role: .cancel) {}
                Button("로그아웃", role: .destructive) {
                    store.logout()
                }
            } message: {
                Text("관리자 관제실에서 로그아웃하시겠습니까?")
            }
            .alert("예약 취소 확인", isPresented: Binding(
                get: { cancelOrderTarget != nil },
                set: { if !$0 { cancelOrderTarget = nil } }
            )) {
                Button("닫기", role: .cancel) { cancelOrderTarget = nil }
                Button("취소 확정", role: .destructive) {
                    if let target = cancelOrderTarget {
                        store.cancelOrder(target, reason: "관제실 취소 처리")
                    }
                    cancelOrderTarget = nil
                }
            } message: {
                if let target = cancelOrderTarget {
                    Text("[\(target.petName) · \(target.hospitalName)] 주문을 취소하시겠습니까?\(target.usedPoints > 0 ? " 사용된 \(BaldongTheme.formatPoints(target.usedPoints))도 고객 계정으로 환원됩니다." : "")")
                }
            }
        }
    }

    private func adminTabBtn(_ idx: Int, _ title: String) -> some View {
        let sel = (selectedTab == idx)
        return Button {
            withAnimation { selectedTab = idx }
        } label: {
            Text(title)
                .font(.system(size: 12, weight: .bold))
                .foregroundColor(sel ? .white : BaldongTheme.textPrimary)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 9)
                .background(sel ? BaldongTheme.accentSky : Color.white)
                .cornerRadius(10)
                .overlay(RoundedRectangle(cornerRadius: 10).stroke(sel ? BaldongTheme.accentSkyDark : BaldongTheme.warmBrown, lineWidth: 1))
        }
        .buttonStyle(.plain)
    }

    private func kpiBox(_ title: String, _ value: String, _ color: Color) -> some View {
        VStack(spacing: 4) {
            Text(title)
                .font(.caption2.bold())
                .foregroundColor(BaldongTheme.textSecondary)
            Text(value)
                .font(.headline)
                .foregroundColor(color)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 10)
        .background(BaldongTheme.softCardBg)
        .cornerRadius(10)
        .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.border, lineWidth: 1))
    }

    private var ordersSection: some View {
        VStack(spacing: 10) {
            if store.orders.isEmpty {
                Text("수신된 예약 오더가 없습니다.")
                    .font(.caption)
                    .foregroundColor(BaldongTheme.textSecondary)
                    .padding(.vertical, 30)
            } else {
                ForEach(store.orders) { order in
                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Text(order.status)
                                .font(.caption.bold())
                                .padding(.horizontal, 8)
                                .padding(.vertical, 3)
                                .background(BaldongTheme.softSkyBg)
                                .foregroundColor(BaldongTheme.accentSkyDark)
                                .cornerRadius(6)
                            Spacer()
                            Text(order.estimatedPrice)
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.textPrimary)
                        }

                        Text("🏥 \(order.hospitalName) · \(order.petName)")
                            .font(.subheadline.bold())
                            .foregroundColor(BaldongTheme.textPrimary)
                        let ownerDisplay: String = {
                            let cleanName = order.ownerName.trimmingCharacters(in: .whitespacesAndNewlines)
                            let cleanPhone = order.ownerPhone.trimmingCharacters(in: .whitespacesAndNewlines)
                            if cleanPhone.isEmpty || cleanName.contains(cleanPhone) {
                                return cleanName
                            }
                            return "\(cleanName) (\(cleanPhone))"
                        }()
                        Text("보호자: \(ownerDisplay)")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textBody)
                        Text("📍 \(order.pickupAddress) · 🕒 \(order.time)")
                            .font(.caption2)
                            .foregroundColor(BaldongTheme.textSecondary)

                        if !order.isCompleted && !order.isCancelled {
                            let primaryGuard = AuthSecurityHelper.primaryDispatchGuard
                            HStack(spacing: 6) {
                                Button {
                                    store.updateOrderAsGuard(
                                        order: order,
                                        newStatus: "배차 확정 (관제실 직배차)",
                                        dispatchStatus: "ACCEPTED",
                                        guardName: primaryGuard.name,
                                        vehicleInfo: primaryGuard.vehicleLabel,
                                        isCompleted: false
                                    )
                                    store.showToast("\(primaryGuard.name) 배차가 확정되었습니다.")
                                } label: {
                                    Text("1호차 배차")
                                        .font(.caption.bold())
                                        .frame(maxWidth: .infinity)
                                        .padding(.vertical, 8)
                                        .background(BaldongTheme.accentTeal)
                                        .foregroundColor(.white)
                                        .cornerRadius(8)
                                }

                                Button {
                                    store.updateOrderAsGuard(
                                        order: order,
                                        newStatus: "안전 귀가 완료 ✅",
                                        dispatchStatus: "COMPLETED",
                                        guardName: order.assignedGuardName.isEmpty ? primaryGuard.name : order.assignedGuardName,
                                        vehicleInfo: order.vehicleInfo.isEmpty ? primaryGuard.vehicleLabel : order.vehicleInfo,
                                        isCompleted: true
                                    )
                                    store.showToast("오더를 완료 처리했습니다.")
                                } label: {
                                    Text("완료 처리")
                                        .font(.caption.bold())
                                        .frame(maxWidth: .infinity)
                                        .padding(.vertical, 8)
                                        .background(BaldongTheme.accentSky)
                                        .foregroundColor(.white)
                                        .cornerRadius(8)
                                }

                                Button {
                                    cancelOrderTarget = order
                                } label: {
                                    Text("취소")
                                        .font(.caption.bold())
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 8)
                                        .background(BaldongTheme.softRedBg)
                                        .foregroundColor(BaldongTheme.accentRed)
                                        .cornerRadius(8)
                                }
                            }
                        }
                    }
                    .baldongCard()
                }
            }
        }
    }

    private var liveGuardsSection: some View {
        let primaryGuard = store.liveGuards.first(where: { $0.isOnline }) ?? store.liveGuards.first
        return VStack(spacing: 10) {
            // 실시간 한국어 Leaflet 관제 지도 (Android Admin 동일)
            BaldongLeafletMapView(
                bookedHospitalName: store.activeOrder?.hospitalName,
                guardLat: primaryGuard?.lat ?? 35.1576,
                guardLng: primaryGuard?.lng ?? 129.0591,
                centerLat: primaryGuard?.lat ?? 35.1576,
                centerLng: primaryGuard?.lng ?? 129.0591,
                zoomLevel: 12,
                filterMode: .all,
                showFilterBar: true
            )
            .frame(height: 240)
            .cornerRadius(14)
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(BaldongTheme.accentSky, lineWidth: 1))

            if store.liveGuards.isEmpty {
                Text("현재 실시간 위치를 송출 중인 가드 차량이 없습니다.")
                    .font(.caption)
                    .foregroundColor(BaldongTheme.textSecondary)
                    .padding(.vertical, 20)
            } else {
                ForEach(store.liveGuards) { g in
                    HStack {
                        VStack(alignment: .leading, spacing: 3) {
                            Text("🚘 \(g.guardName)")
                                .font(.subheadline.bold())
                                .foregroundColor(BaldongTheme.textPrimary)
                            Text(g.carPlate)
                                .font(.caption)
                                .foregroundColor(BaldongTheme.textSecondary)
                            Text("좌표: \(String(format: "%.4f", g.lat)), \(String(format: "%.4f", g.lng))")
                                .font(.caption2.monospaced())
                                .foregroundColor(BaldongTheme.textSecondary)
                        }
                        Spacer()
                        Text(g.status)
                            .font(.caption.bold())
                            .padding(.horizontal, 8)
                            .padding(.vertical, 4)
                            .background(g.isOnline ? BaldongTheme.softGreenBg : BaldongTheme.softSlateBg)
                            .foregroundColor(g.isOnline ? BaldongTheme.accentGreenDark : BaldongTheme.textSecondary)
                            .cornerRadius(8)
                    }
                    .baldongCard()
                }
            }
        }
    }

    private var sosAlertsSection: some View {
        VStack(spacing: 10) {
            if store.sosAlerts.isEmpty {
                Text("🟢 접수된 현장 SOS 긴급 경보가 없습니다.")
                    .font(.caption.bold())
                    .foregroundColor(BaldongTheme.accentGreenDark)
                    .padding(.vertical, 30)
            } else {
                ForEach(store.sosAlerts) { sos in
                    VStack(alignment: .leading, spacing: 6) {
                        HStack {
                            Text("🚨 \(sos.guardName)")
                                .font(.subheadline.bold())
                                .foregroundColor(BaldongTheme.accentRed)
                            Spacer()
                            Text(sos.status)
                                .font(.caption2.bold())
                                .padding(.horizontal, 7)
                                .padding(.vertical, 3)
                                .background(BaldongTheme.softRedBg)
                                .foregroundColor(BaldongTheme.accentRed)
                                .cornerRadius(6)
                        }
                        Text(sos.reason)
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text("\(sos.carPlate) · 좌표: \(String(format: "%.4f", sos.lat)), \(String(format: "%.4f", sos.lng))")
                            .font(.caption2.monospaced())
                            .foregroundColor(BaldongTheme.textSecondary)
                    }
                    .baldongCard(borderColor: BaldongTheme.accentRed)
                }
            }
        }
    }
}
