import SwiftUI
import UIKit

// MARK: - 대표자 전용 실시간 통합 관제 대시보드 (Android AdminDashboardScreen.kt 100% 1:1 동기화)
struct AdminDashboardView: View {
    @EnvironmentObject var store: BaldongAppStore

    // 0: 예약/배차, 1: 회원/포인트, 2: 정산/SOS, 3: 공지/푸시 (Android 4탭 1:1)
    @State private var selectedTab: Int = 0
    @State private var searchQuery: String = ""
    @State private var showLiveGuardMap: Bool = false

    // 확인 팝업 / 시트 상태
    @State private var showLogoutConfirm: Bool = false
    @State private var orderToDelete: BookingItem? = nil
    @State private var orderToSettleOrRefund: BookingItem? = nil
    @State private var memberForCustomPoints: AdminCloudUser? = nil

    // 공지/푸시 작성 상태
    @State private var broadcastTitle: String = ""
    @State private var broadcastBody: String = ""
    @State private var isSendingBroadcast: Bool = false

    // MARK: - 집계 계산 (Android 1:1)
    private func isExcludedOrder(_ order: BookingItem) -> Bool {
        let up = order.dispatchStatus.uppercased()
        return up == "REFUNDED" || up == "CANCELLED" || order.status.contains("환불") || order.status.contains("취소")
    }

    private var validTotalAmount: Int {
        store.orders
            .filter { !isExcludedOrder($0) }
            .reduce(0) { acc, order in
                acc + Self.parseWonAmount(order.estimatedPrice) +
                    ((order.extraFeeAmount > 0 && order.extraFeePaid) ? order.extraFeeAmount : 0)
            }
    }

    private var activeOrdersCount: Int {
        store.orders.filter { !$0.isCompleted && !isExcludedOrder($0) }.count
    }

    private var activeSosAlerts: [GuardSosAlertItem] {
        store.sosAlerts.filter { $0.isActive }
    }

    private var pendingSettlementCount: Int {
        store.settlementRequests.filter { $0.isPending }.count
    }

    private var activeGuardDirectory: [GuardAccountProfile] {
        let list = AuthSecurityHelper.guardDirectory.filter { !$0.isDeleted }
        return list.isEmpty ? [AuthSecurityHelper.primaryDispatchGuard] : list
    }

    private var filteredOrders: [BookingItem] {
        let q = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard !q.isEmpty else { return store.orders }
        return store.orders.filter {
            $0.petName.lowercased().contains(q) ||
            $0.ownerName.lowercased().contains(q) ||
            $0.hospitalName.lowercased().contains(q) ||
            $0.assignedGuardName.lowercased().contains(q) ||
            $0.status.lowercased().contains(q)
        }
    }

    private var filteredMembers: [AdminCloudUser] {
        let q = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard !q.isEmpty else { return store.adminMembers }
        return store.adminMembers.filter {
            $0.name.lowercased().contains(q) ||
            $0.phone.lowercased().contains(q) ||
            $0.email.lowercased().contains(q) ||
            $0.address.lowercased().contains(q) ||
            $0.petSummary.lowercased().contains(q)
        }
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 12) {
                    // 1. 가드 현장 응급 SOS 실시간 긴급 수신 배너 (미처리 SOS 발생 시 최상단 고정)
                    if let topSos = activeSosAlerts.first {
                        topSosUrgentBanner(topSos)
                    }

                    // 2. 회원 DB 동기화 오류 배너 (문제 발생 시 노출)
                    if let syncErr = store.adminMembersSyncError, !syncErr.isEmpty {
                        HStack(alignment: .top, spacing: 6) {
                            Text("⚠️ \(syncErr)")
                                .font(.system(size: 11.5, weight: .bold))
                                .foregroundColor(Color(hex: 0xB91C1C))
                            Spacer()
                        }
                        .padding(10)
                        .background(BaldongTheme.softRedBg)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(Color(hex: 0xFCA5A5), lineWidth: 1))
                    }

                    // 3. 다크 네이비 실적 & 가드 출근 현황 요약 카드 (Android 1:1)
                    summaryDashboardCard

                    // 4. 선택적 실시간 한국어 Leaflet 관제 지도
                    if showLiveGuardMap {
                        liveGuardMapCard
                    }

                    // 5. 상단 4개 탭 (예약/배차 · 회원/포인트 · 정산/SOS · 공지/푸시)
                    adminFourTabBar

                    // 6. 공용 검색 바 (탭 0, 1)
                    if selectedTab == 0 || selectedTab == 1 {
                        searchBarView
                    }

                    // 7. 탭별 본문
                    switch selectedTab {
                    case 0:
                        ordersSection
                    case 1:
                        membersSection
                    case 2:
                        settlementAndSosSection
                    default:
                        broadcastSection
                    }
                }
                .padding(14)
            }
            .scrollDismissesKeyboard(.interactively)
            .baldongKeyboardDoneToolbar()
            .background(Color(hex: 0xF8FAFC).ignoresSafeArea())
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    HStack(spacing: 6) {
                        Text("👑").font(.system(size: 18))
                        VStack(alignment: .leading, spacing: 1) {
                            Text("발자국동행 총괄 관리자")
                                .font(.system(size: 14.5, weight: .bold))
                                .foregroundColor(BaldongTheme.textPrimary)
                            Text("대표 계정: \(store.currentAdminName) (Firebase 실인증)")
                                .font(.system(size: 10, weight: .bold))
                                .foregroundColor(BaldongTheme.accentAmber)
                        }
                    }
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("로그아웃") {
                        showLogoutConfirm = true
                    }
                    .font(.system(size: 13, weight: .bold))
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
            .alert("🗑️ 예약 영구 삭제 확인", isPresented: Binding(
                get: { orderToDelete != nil },
                set: { if !$0 { orderToDelete = nil } }
            )) {
                Button("취소", role: .cancel) { orderToDelete = nil }
                Button("영구 삭제", role: .destructive) {
                    if let target = orderToDelete {
                        store.adminDeleteOrder(target)
                    }
                    orderToDelete = nil
                }
            } message: {
                if let target = orderToDelete {
                    Text("[\(target.petName) / \(target.hospitalName)] 예약을 Firestore 서버 DB에서 완전히 삭제하시겠습니까?\n(삭제 후 복구할 수 없습니다.)")
                }
            }
            .sheet(item: $orderToSettleOrRefund) { target in
                AdminOrderSettleRefundSheet(order: target) { ok, msg in
                    store.showToast(ok ? msg : "❌ \(msg)")
                }
                .presentationDetents([.medium])
            }
            .sheet(item: $memberForCustomPoints) { targetMember in
                AdminMemberPointsSheet(member: targetMember) { ok, msg in
                    store.showToast(ok ? msg : "❌ \(msg)")
                }
                .presentationDetents([.medium])
            }
        }
    }

    // MARK: - 🚨 최상단 긴급 SOS 배너
    private func topSosUrgentBanner(_ topSos: GuardSosAlertItem) -> some View {
        let matchedGuard = activeGuardDirectory.first { profile in
            let firstToken = profile.name.components(separatedBy: " ").first ?? profile.name
            return profile.name == topSos.guardName || topSos.guardName.contains(firstToken)
        }
        let guardPhone = matchedGuard?.phone ?? AuthSecurityHelper.officialSupportPhone

        return VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("🚨 가드 현장 응급 SOS 수신 (\(activeSosAlerts.count)건)")
                    .font(.system(size: 13.5, weight: .heavy))
                    .foregroundColor(.white)
                Spacer()
                Text(Self.formatAdminTimestamp(topSos.createdAt))
                    .font(.system(size: 11, weight: .bold))
                    .foregroundColor(Color(hex: 0xFEE2E2))
            }

            Text("👨‍✈️ \(topSos.guardName)\(topSos.carPlate.isEmpty ? "" : " (\(topSos.carPlate))") · \(topSos.reason)")
                .font(.system(size: 12, weight: .semibold))
                .foregroundColor(.white)

            if topSos.lat > 1.0 && topSos.lng > 1.0 {
                Text("📍 GPS: \(String(format: "%.5f", topSos.lat)), \(String(format: "%.5f", topSos.lng))")
                    .font(.system(size: 11))
                    .foregroundColor(Color(hex: 0xFECACA))
            }

            HStack(spacing: 6) {
                Button {
                    PhoneDialHelper.dial(guardPhone)
                } label: {
                    Text("📞 가드 전화")
                        .font(.system(size: 11, weight: .heavy))
                        .foregroundColor(Color(hex: 0xB91C1C))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(Color.white)
                        .cornerRadius(8)
                }
                .buttonStyle(.plain)

                if topSos.lat > 1.0 && topSos.lng > 1.0 {
                    Button {
                        if let url = URL(string: "https://map.naver.com/v5/search/\(topSos.lat),\(topSos.lng)") {
                            UIApplication.shared.open(url)
                        }
                    } label: {
                        Text("📍 위치 지도")
                            .font(.system(size: 11, weight: .bold))
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 8)
                            .background(Color(hex: 0x991B1B))
                            .cornerRadius(8)
                    }
                    .buttonStyle(.plain)
                }

                Button {
                    FirebaseSyncService.shared.resolveGuardSosAlert(
                        alertId: topSos.id,
                        resolverName: store.currentAdminName
                    ) { ok in
                        DispatchQueue.main.async {
                            store.showToast(
                                ok
                                    ? "✅ [\(topSos.guardName)] SOS 긴급 호출이 확인/처리 완료되었습니다."
                                    : "❌ SOS 상태 반영 실패 (권한/네트워크 확인)"
                            )
                        }
                    }
                } label: {
                    Text("✅ 처리 완료")
                        .font(.system(size: 11, weight: .heavy))
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(Color(hex: 0x16A34A))
                        .cornerRadius(8)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(12)
        .background(BaldongTheme.accentRed)
        .cornerRadius(14)
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(Color(hex: 0xFCA5A5), lineWidth: 2))
    }

    // MARK: - 📊 요약 대시보드 카드 + 가드 출근 스트립 (Android 1:1)
    private var summaryDashboardCard: some View {
        let onlineCount = activeGuardDirectory.filter { isGuardOnline($0) }.count

        return VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("📊 발자국동행 실시간 실적 & 운용 현황")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(Color(hex: 0x38BDF8))
                Spacer()
                Button {
                    withAnimation { showLiveGuardMap.toggle() }
                } label: {
                    Text(showLiveGuardMap ? "🗺️ 지도 접기" : "🗺️ 실시간 지도")
                        .font(.system(size: 10.5, weight: .bold))
                        .foregroundColor(Color(hex: 0xE0F2FE))
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                        .background(Color(hex: 0x1E293B))
                        .cornerRadius(8)
                        .overlay(RoundedRectangle(cornerRadius: 8).stroke(Color(hex: 0x38BDF8).opacity(0.6), lineWidth: 1))
                }
                .buttonStyle(.plain)
            }

            Divider().background(Color.white.opacity(0.2))

            HStack {
                VStack(spacing: 3) {
                    Text("👥 실가입 회원")
                        .font(.system(size: 10))
                        .foregroundColor(Color(hex: 0x94A3B8))
                    Text("\(store.adminMembers.count) 명")
                        .font(.system(size: 15, weight: .bold))
                        .foregroundColor(.white)
                }
                .frame(maxWidth: .infinity)

                VStack(spacing: 3) {
                    Text("🚘 진행/전체 오더")
                        .font(.system(size: 10))
                        .foregroundColor(Color(hex: 0x94A3B8))
                    Text("\(activeOrdersCount) / \(store.orders.count) 건")
                        .font(.system(size: 15, weight: .bold))
                        .foregroundColor(Color(hex: 0x4ADE80))
                }
                .frame(maxWidth: .infinity)

                VStack(spacing: 3) {
                    Text("💰 유효 결제액")
                        .font(.system(size: 10))
                        .foregroundColor(Color(hex: 0x94A3B8))
                    Text(BaldongTheme.formatWon(validTotalAmount))
                        .font(.system(size: 14.5, weight: .bold))
                        .foregroundColor(Color(hex: 0xFBBF24))
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                }
                .frame(maxWidth: .infinity)
            }

            Divider().background(Color.white.opacity(0.15))

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    Text("가드 출근(\(onlineCount)/\(activeGuardDirectory.count)):")
                        .font(.system(size: 10.5, weight: .bold))
                        .foregroundColor(Color(hex: 0x94A3B8))

                    ForEach(activeGuardDirectory) { profile in
                        let live = findLiveGuard(profile)
                        let isOn = live?.isOnline == true
                        let shortName = profile.name.components(separatedBy: " ").first ?? profile.name
                        let dists = (live?.serviceDistricts.isEmpty == false) ? live!.serviceDistricts : ["부산 전체"]
                        let distSummary = dists.count <= 2
                            ? dists.joined(separator: "·")
                            : "\(dists.prefix(2).joined(separator: "·")) 외 \(dists.count - 2)"
                        Text("\(isOn ? "🟢" : "⚫") \(shortName) · \(isOn ? "운행중" : "퇴근") · 📍\(distSummary)")
                            .font(.system(size: 10, weight: .bold))
                            .foregroundColor(isOn ? Color(hex: 0x86EFAC) : Color(hex: 0xCBD5E1))
                            .padding(.horizontal, 8)
                            .padding(.vertical, 4)
                            .background(isOn ? Color(hex: 0x14532D) : Color(hex: 0x1E293B))
                            .cornerRadius(20)
                            .overlay(
                                RoundedRectangle(cornerRadius: 20)
                                    .stroke(isOn ? Color(hex: 0x22C55E) : Color(hex: 0x475569), lineWidth: 1)
                            )
                    }
                }
            }
        }
        .padding(14)
        .background(Color(hex: 0x0F172A))
        .cornerRadius(16)
    }

    private func findLiveGuard(_ profile: GuardAccountProfile) -> GuardLiveLocation? {
        let firstToken = profile.name.components(separatedBy: " ").first ?? profile.name
        return store.liveGuards.first(where: {
            $0.guardName == profile.name || $0.guardName.contains(firstToken)
        })
    }

    private func isGuardOnline(_ profile: GuardAccountProfile) -> Bool {
        findLiveGuard(profile)?.isOnline == true
    }

    // MARK: - 🗺️ 실시간 가드 위치 관제 지도 (확장 시 표시)
    private var liveGuardMapCard: some View {
        let primaryGuard = store.liveGuards.first(where: { $0.isOnline }) ?? store.liveGuards.first
        return VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("🗺️ 실시간 가드 차량 GPS 관제 지도")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(BaldongTheme.textPrimary)
                Spacer()
                Text(store.cloudStatusText)
                    .font(.caption2)
                    .foregroundColor(BaldongTheme.textSecondary)
            }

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
            .frame(height: 220)
            .cornerRadius(12)
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.accentSky, lineWidth: 1))
        }
        .baldongCard(borderColor: BaldongTheme.accentSky)
    }

    // MARK: - 4탭 선택 바 (Android FilterChip 4탭 1:1)
    private var adminFourTabBar: some View {
        let opsBadge = pendingSettlementCount + activeSosAlerts.count
        return ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 6) {
                adminTabChip(0, title: "🚘 예약/배차", alertHighlight: false)
                adminTabChip(1, title: "👥 회원/포인트", alertHighlight: false)
                adminTabChip(
                    2,
                    title: opsBadge > 0 ? "💸 정산/SOS (\(opsBadge))" : "💸 정산/SOS",
                    alertHighlight: opsBadge > 0 && selectedTab != 2
                )
                adminTabChip(3, title: "📢 공지/푸시", alertHighlight: false)
            }
        }
    }

    private func adminTabChip(_ idx: Int, title: String, alertHighlight: Bool) -> some View {
        let sel = (selectedTab == idx)
        return Button {
            withAnimation(.easeInOut(duration: 0.15)) { selectedTab = idx }
        } label: {
            Text(title)
                .font(.system(size: 11.5, weight: .bold))
                .foregroundColor(sel ? .white : (alertHighlight ? BaldongTheme.accentRed : BaldongTheme.textPrimary))
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .background(sel ? BaldongTheme.accentSky : Color.white)
                .cornerRadius(10)
                .overlay(
                    RoundedRectangle(cornerRadius: 10)
                        .stroke(sel ? BaldongTheme.accentSkyDark : (alertHighlight ? BaldongTheme.accentRed : Color(hex: 0xCBD5E1)), lineWidth: 1)
                )
        }
        .buttonStyle(.plain)
    }

    // MARK: - 공용 검색 바 (탭 0 · 탭 1)
    private var searchBarView: some View {
        HStack(spacing: 8) {
            TextField(
                selectedTab == 0
                    ? "🔍 반려동물·보호자·병원·가드명 검색"
                    : "🔍 회원명·전화번호·이메일·반려동물 검색",
                text: $searchQuery
            )
            .font(.system(size: 12.5))
            .textInputAutocapitalization(.never)
            .autocorrectionDisabled(true)

            if !searchQuery.isEmpty {
                Button {
                    searchQuery = ""
                } label: {
                    Text("✕")
                        .font(.system(size: 13, weight: .bold))
                        .foregroundColor(.gray)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
        .background(Color.white)
        .cornerRadius(10)
        .overlay(RoundedRectangle(cornerRadius: 10).stroke(Color(hex: 0xCBD5E1), lineWidth: 1))
    }

    // MARK: - 🚘 탭 0: 전체 예약 및 배차 통제 목록 (Android 1:1)
    private var ordersSection: some View {
        let items = filteredOrders
        return LazyVStack(spacing: 10) {
            HStack {
                Text("🚘 전체 예약 및 배차 통제 목록")
                    .font(.system(size: 14.5, weight: .bold))
                    .foregroundColor(BaldongTheme.textPrimary)
                Spacer()
                Text("표시 \(items.count)건")
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(BaldongTheme.accentSky)
            }

            if items.isEmpty {
                emptyBox("표시할 예약/배차 건이 없습니다.")
            } else {
                ForEach(items) { order in
                    adminOrderCard(order)
                }
            }
        }
    }

    private func adminOrderCard(_ order: BookingItem) -> some View {
        let resolvedGuard = AuthSecurityHelper.resolveGuardForBooking(
            assignedGuardName: order.assignedGuardName,
            vehicleInfo: order.vehicleInfo
        )
        let isRedStatus =
            order.status.contains("환불") ||
            order.status.contains("거절") ||
            order.status.contains("취소") ||
            order.dispatchStatus.caseInsensitiveCompare("CANCELLED") == .orderedSame ||
            order.dispatchStatus.caseInsensitiveCompare("REFUNDED") == .orderedSame
        let canDispatchGuard =
            !order.isCompleted &&
            !order.status.contains("취소") &&
            !order.status.contains("환불") &&
            !order.dispatchStatus.contains("취소") &&
            !order.isCancelled

        return VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text(order.serviceType)
                    .font(.system(size: 11, weight: .bold))
                    .foregroundColor(BaldongTheme.accentSky)
                    .padding(.horizontal, 7)
                    .padding(.vertical, 3)
                    .background(Color(hex: 0xE0F2FE))
                    .cornerRadius(6)
                Spacer()
                Text(order.status)
                    .font(.system(size: 11, weight: .bold))
                    .foregroundColor(isRedStatus ? BaldongTheme.accentRed : Color(hex: 0x16A34A))
                    .lineLimit(1)
            }

            Divider()

            HStack(alignment: .top, spacing: 8) {
                Text(order.species.contains("고양이") ? "🐱" : "🐶")
                    .font(.system(size: 22))
                VStack(alignment: .leading, spacing: 3) {
                    Text("\(order.petName) (\(order.ownerName))")
                        .font(.system(size: 14, weight: .bold))
                        .foregroundColor(BaldongTheme.textPrimary)
                    Text("🏥 방문 병원: \(order.hospitalName)")
                        .font(.system(size: 12))
                        .foregroundColor(BaldongTheme.textBody)
                    let displayGuard = order.assignedGuardName.isEmpty ? resolvedGuard.name : order.assignedGuardName
                    Text("👨‍✈️ 배차 가드: \(displayGuard) (\(resolvedGuard.plateNumber))")
                        .font(.system(size: 11.5, weight: .semibold))
                        .foregroundColor(BaldongTheme.accentSky)
                    Text("⏰ 일시: \(order.time) | 💳 \(order.estimatedPrice)")
                        .font(.system(size: 11))
                        .foregroundColor(BaldongTheme.textSecondary)
                    if order.extraFeeAmount > 0 {
                        let extraReasonSuffix = order.extraFeeReason.isEmpty ? "" : " (\(order.extraFeeReason))"
                        Text(
                            order.extraFeePaid
                                ? "💳 추가금 +\(BaldongTheme.formatWon(order.extraFeeAmount)) 완납\(extraReasonSuffix)"
                                : "⏳ 추가금 +\(BaldongTheme.formatWon(order.extraFeeAmount)) 미결제\(extraReasonSuffix)"
                        )
                        .font(.system(size: 10.5, weight: .bold))
                        .foregroundColor(order.extraFeePaid ? Color(hex: 0x15803D) : Color(hex: 0xB91C1C))
                        .padding(.horizontal, 6)
                        .padding(.vertical, 2)
                        .background(order.extraFeePaid ? Color(hex: 0xDCFCE7) : Color(hex: 0xFEE2E2))
                        .cornerRadius(6)
                    }
                }
            }

            HStack(spacing: 6) {
                Button {
                    let guards = activeGuardDirectory
                    guard !guards.isEmpty else {
                        store.showToast("배정 가능한 활성 가드가 없습니다.")
                        return
                    }
                    let currentIdx = guards.firstIndex(where: { $0.name == order.assignedGuardName }) ?? -1
                    let nextGuard = guards[(currentIdx + 1) % guards.count]
                    store.updateOrderAsGuard(
                        order: order,
                        newStatus: "배차 확정 (관리자 배정: \(nextGuard.name))",
                        dispatchStatus: "배차 수락",
                        guardName: nextGuard.name,
                        vehicleInfo: nextGuard.vehicleLabel,
                        isCompleted: false
                    )
                    store.showToast("👨‍✈️ \(nextGuard.name) (\(nextGuard.plateNumber))에게 실시간 배차가 완료되었습니다!")
                } label: {
                    Text(canDispatchGuard ? "👨‍✈️ 가드 배차" : "배차 불가")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(canDispatchGuard ? BaldongTheme.accentSky : Color(hex: 0x94A3B8))
                        .cornerRadius(8)
                }
                .disabled(!canDispatchGuard)
                .buttonStyle(.plain)

                Button {
                    orderToSettleOrRefund = order
                } label: {
                    Text("💳 정산/환불")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(BaldongTheme.accentAmber)
                        .cornerRadius(8)
                }
                .buttonStyle(.plain)

                Button {
                    orderToDelete = order
                } label: {
                    Text("🗑️ DB 삭제")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(BaldongTheme.accentRed)
                        .cornerRadius(8)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(14)
        .background(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .fill(Color.white)
                .shadow(color: Color.black.opacity(0.03), radius: 3, x: 0, y: 1)
        )
        .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(Color(hex: 0xE2E8F0), lineWidth: 1))
    }

    // MARK: - 👥 탭 1: 전체 가입 회원 DB 및 포인트 제어 (Android 1:1)
    private var membersSection: some View {
        let items = filteredMembers
        return LazyVStack(spacing: 10) {
            HStack {
                Text("👥 전체 가입 회원 DB 및 포인트 제어")
                    .font(.system(size: 14.5, weight: .bold))
                    .foregroundColor(BaldongTheme.textPrimary)
                Spacer()
                Text("총 \(items.count)명")
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(BaldongTheme.accentSky)
            }

            if items.isEmpty {
                emptyBox("조회된 가입 회원이 없습니다.")
            } else {
                ForEach(items) { member in
                    adminMemberCard(member)
                }
            }
        }
    }

    private func adminMemberCard(_ member: AdminCloudUser) -> some View {
        let providerBadge: String = {
            switch member.provider {
            case "Google": return "🔴 Google"
            case "Kakao": return "💛 카카오톡"
            case "Apple": return "🍎 Apple"
            case "Naver": return "💚 네이버"
            default: return "🔐 \(member.provider)"
            }
        }()

        return VStack(alignment: .leading, spacing: 8) {
            HStack {
                HStack(spacing: 8) {
                    Text("👤").font(.system(size: 20))
                    VStack(alignment: .leading, spacing: 2) {
                        Text(member.name)
                            .font(.system(size: 14, weight: .bold))
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text("📞 \(member.phone)")
                            .font(.system(size: 12, weight: .bold))
                            .foregroundColor(BaldongTheme.accentSky)
                    }
                }
                Spacer()
                Text("💰 \(BaldongTheme.formatPoints(member.points))")
                    .font(.system(size: 12, weight: .heavy))
                    .foregroundColor(BaldongTheme.accentAmber)
                    .padding(.horizontal, 9)
                    .padding(.vertical, 4)
                    .background(Color(hex: 0xFEF3C7))
                    .cornerRadius(20)
            }

            Text("\(providerBadge)\(member.email.isEmpty ? "" : " · \(member.email)")")
                .font(.system(size: 11.5))
                .foregroundColor(Color(hex: 0x475569))
            Text("📍 주소: \(member.address)")
                .font(.system(size: 11.5))
                .foregroundColor(member.address == "주소 미등록" ? BaldongTheme.textSecondary : BaldongTheme.textBody)
            Text("🐾 등록 반려동물: \(member.petSummary)")
                .font(.system(size: 11.5))
                .foregroundColor(BaldongTheme.textSecondary)

            HStack(spacing: 5) {
                Button {
                    let digits = member.phone.filter { $0.isNumber }
                    if digits.count < 8 {
                        store.showToast("등록된 연락처가 없습니다.")
                    } else {
                        PhoneDialHelper.dial(member.phone)
                    }
                } label: {
                    Text("📞 전화")
                        .font(.system(size: 10.5, weight: .bold))
                        .foregroundColor(BaldongTheme.accentSky)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 7)
                        .background(Color.white)
                        .cornerRadius(8)
                        .overlay(RoundedRectangle(cornerRadius: 8).stroke(Color(hex: 0xCBD5E1), lineWidth: 1))
                }
                .buttonStyle(.plain)

                Button {
                    FirebaseSyncService.shared.adminAdjustUserPointsInCloud(
                        targetDocId: member.docId,
                        deltaPoints: 3_000,
                        reasonTitle: "📸 [관리자 검토 승인] 생생후기 (사진+글) 3,000P 지급"
                    ) { ok, newPts in
                        DispatchQueue.main.async {
                            store.showToast(
                                ok
                                    ? "✅ [\(member.name)]님께 +3,000P 실지급 완료! (보유: \(BaldongTheme.formatPoints(newPts)))"
                                    : "❌ 포인트 지급 실패 (권한 또는 회원 문서 확인 필요)"
                            )
                        }
                    }
                } label: {
                    Text("📸 +3천P")
                        .font(.system(size: 10.5, weight: .bold))
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 7)
                        .background(BaldongTheme.accentAmber)
                        .cornerRadius(8)
                }
                .buttonStyle(.plain)

                Button {
                    FirebaseSyncService.shared.adminAdjustUserPointsInCloud(
                        targetDocId: member.docId,
                        deltaPoints: 10_000,
                        reasonTitle: "📝 [관리자 검토 승인] 블로그/유튜브 포스팅 10,000P 지급"
                    ) { ok, newPts in
                        DispatchQueue.main.async {
                            store.showToast(
                                ok
                                    ? "✅ [\(member.name)]님께 +10,000P 실지급 완료! (보유: \(BaldongTheme.formatPoints(newPts)))"
                                    : "❌ 포인트 지급 실패 (권한 또는 회원 문서 확인 필요)"
                            )
                        }
                    }
                } label: {
                    Text("📝 +1만P")
                        .font(.system(size: 10.5, weight: .bold))
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 7)
                        .background(Color(hex: 0x7C3AED))
                        .cornerRadius(8)
                }
                .buttonStyle(.plain)

                Button {
                    memberForCustomPoints = member
                } label: {
                    Text("💰 직접조정")
                        .font(.system(size: 10, weight: .bold))
                        .foregroundColor(BaldongTheme.textPrimary)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 7)
                        .background(Color.white)
                        .cornerRadius(8)
                        .overlay(RoundedRectangle(cornerRadius: 8).stroke(Color(hex: 0xCBD5E1), lineWidth: 1))
                }
                .buttonStyle(.plain)
            }
        }
        .padding(14)
        .background(Color.white)
        .cornerRadius(14)
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(Color(hex: 0xE2E8F0), lineWidth: 1))
    }

    // MARK: - 💸 탭 2: 가드 주간 정산 승인/반려 & 🚨 SOS 응급 호출 이력 (Android 1:1)
    private var settlementAndSosSection: some View {
        LazyVStack(spacing: 12) {
            // A. 가드 주간 정산 신청 목록
            HStack {
                Text("💸 가드 주간 정산 입금 신청 승인")
                    .font(.system(size: 14.5, weight: .bold))
                    .foregroundColor(BaldongTheme.textPrimary)
                Spacer()
                Text("대기 \(pendingSettlementCount)건 / 총 \(store.settlementRequests.count)건")
                    .font(.system(size: 11.5, weight: .bold))
                    .foregroundColor(BaldongTheme.accentAmber)
            }

            if store.settlementRequests.isEmpty {
                emptyBox("접수된 가드 정산 입금 신청 내역이 없습니다.")
            } else {
                ForEach(store.settlementRequests) { req in
                    settlementCard(req)
                }
            }

            // B. 가드 현장 SOS 응급 호출 이력
            HStack {
                Text("🚨 가드 현장 SOS 응급 호출 이력")
                    .font(.system(size: 14.5, weight: .bold))
                    .foregroundColor(BaldongTheme.textPrimary)
                Spacer()
                Text("미처리 \(activeSosAlerts.count)건")
                    .font(.system(size: 11.5, weight: .bold))
                    .foregroundColor(BaldongTheme.accentRed)
            }
            .padding(.top, 6)

            if store.sosAlerts.isEmpty {
                HStack {
                    Text("접수된 현장 SOS 호출 이력이 없습니다. (정상 안전 운행 중)")
                        .font(.system(size: 12, weight: .medium))
                        .foregroundColor(Color(hex: 0x16A34A))
                    Spacer()
                }
                .padding(16)
                .background(Color.white)
                .cornerRadius(12)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color(hex: 0xE2E8F0), lineWidth: 1))
            } else {
                ForEach(store.sosAlerts) { alert in
                    sosHistoryCard(alert)
                }
            }
        }
    }

    private func settlementCard(_ req: GuardSettlementRequestItem) -> some View {
        let badgeBg: Color = req.isApproved ? Color(hex: 0xDCFCE7) : (req.isPending ? Color(hex: 0xFEF3C7) : Color(hex: 0xFEE2E2))
        let badgeFg: Color = req.isApproved ? Color(hex: 0x15803D) : (req.isPending ? Color(hex: 0xB45309) : Color(hex: 0xB91C1C))

        return VStack(alignment: .leading, spacing: 6) {
            HStack {
                Text("👨‍✈️ \(req.guardName)\(req.carPlate.isEmpty ? "" : " (\(req.carPlate))")")
                    .font(.system(size: 13.5, weight: .bold))
                    .foregroundColor(BaldongTheme.textPrimary)
                Spacer()
                Text(req.status)
                    .font(.system(size: 11, weight: .bold))
                    .foregroundColor(badgeFg)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 3)
                    .background(badgeBg)
                    .cornerRadius(20)
            }

            Text("🏦 입금 계좌: \(req.bankAccount.isEmpty ? "계좌 미입력" : req.bankAccount)")
                .font(.system(size: 12, weight: .semibold))
                .foregroundColor(BaldongTheme.textBody)

            Text("💰 실지급액(80%): \(BaldongTheme.formatWon(req.netAmount)) (총매출 \(BaldongTheme.formatWon(req.grossAmount)) · \(req.orderCount)건) · \(Self.formatAdminTimestamp(req.requestedAt))")
                .font(.system(size: 11.5, weight: .bold))
                .foregroundColor(BaldongTheme.accentSky)

            if req.isPending {
                HStack(spacing: 8) {
                    Button {
                        FirebaseSyncService.shared.updateSettlementRequestStatus(
                            requestId: req.id,
                            newStatus: "입금 완료",
                            adminName: store.currentAdminName
                        ) { ok in
                            DispatchQueue.main.async {
                                store.showToast(
                                    ok
                                        ? "✅ [\(req.guardName)] \(BaldongTheme.formatWon(req.netAmount)) 입금 완료 처리됨 (가드 앱 즉시 반영)"
                                        : "❌ 정산 승인 처리 실패"
                                )
                            }
                        }
                    } label: {
                        Text("✅ 입금 완료 승인")
                            .font(.system(size: 11.5, weight: .bold))
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 8)
                            .background(Color(hex: 0x16A34A))
                            .cornerRadius(8)
                    }
                    .buttonStyle(.plain)

                    Button {
                        FirebaseSyncService.shared.updateSettlementRequestStatus(
                            requestId: req.id,
                            newStatus: "반려",
                            adminName: store.currentAdminName
                        ) { ok in
                            DispatchQueue.main.async {
                                store.showToast(
                                    ok
                                        ? "⚠️ [\(req.guardName)] 정산 신청이 반려 처리되었습니다."
                                        : "❌ 정산 반려 처리 실패"
                                )
                            }
                        }
                    } label: {
                        Text("❌ 반려")
                            .font(.system(size: 11.5, weight: .bold))
                            .foregroundColor(BaldongTheme.accentRed)
                            .padding(.horizontal, 18)
                            .padding(.vertical, 8)
                            .background(Color.white)
                            .cornerRadius(8)
                            .overlay(RoundedRectangle(cornerRadius: 8).stroke(BaldongTheme.accentRed, lineWidth: 1))
                    }
                    .buttonStyle(.plain)
                }
                .padding(.top, 2)
            }
        }
        .padding(14)
        .background(Color.white)
        .cornerRadius(14)
        .overlay(
            RoundedRectangle(cornerRadius: 14)
                .stroke(req.isPending ? Color(hex: 0xF59E0B) : Color(hex: 0xE2E8F0), lineWidth: 1)
        )
    }

    private func sosHistoryCard(_ alert: GuardSosAlertItem) -> some View {
        VStack(alignment: .leading, spacing: 5) {
            HStack {
                Text("\(alert.isActive ? "🚨" : "✅") \(alert.guardName)\(alert.carPlate.isEmpty ? "" : " (\(alert.carPlate))")")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(alert.isActive ? Color(hex: 0xB91C1C) : BaldongTheme.textPrimary)
                Spacer()
                Text("\(alert.status) · \(Self.formatAdminTimestamp(alert.createdAt))")
                    .font(.system(size: 10.5, weight: .bold))
                    .foregroundColor(alert.isActive ? BaldongTheme.accentRed : BaldongTheme.textSecondary)
            }

            Text(alert.reason)
                .font(.system(size: 12))
                .foregroundColor(BaldongTheme.textBody)

            if alert.lat > 1.0 && alert.lng > 1.0 {
                Text("📍 GPS: \(String(format: "%.5f", alert.lat)), \(String(format: "%.5f", alert.lng))")
                    .font(.system(size: 11))
                    .foregroundColor(BaldongTheme.textSecondary)
            }

            if alert.isActive {
                Button {
                    FirebaseSyncService.shared.resolveGuardSosAlert(
                        alertId: alert.id,
                        resolverName: store.currentAdminName
                    ) { ok in
                        DispatchQueue.main.async {
                            store.showToast(ok ? "✅ SOS 처리 완료 반영됨" : "❌ 처리 실패")
                        }
                    }
                } label: {
                    Text("✅ 현장 확인 및 SOS 해제 처리")
                        .font(.system(size: 11.5, weight: .bold))
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(Color(hex: 0x16A34A))
                        .cornerRadius(8)
                }
                .buttonStyle(.plain)
                .padding(.top, 2)
            }
        }
        .padding(12)
        .background(alert.isActive ? BaldongTheme.softRedBg : Color.white)
        .cornerRadius(12)
        .overlay(
            RoundedRectangle(cornerRadius: 12)
                .stroke(alert.isActive ? Color(hex: 0xEF4444) : Color(hex: 0xE2E8F0), lineWidth: 1)
        )
    }

    // MARK: - 📢 탭 3: 전체 회원 공지 & 푸시 알림 발송 (Android 1:1)
    private var broadcastSection: some View {
        let canSend = !isSendingBroadcast &&
            !broadcastTitle.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty &&
            !broadcastBody.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty

        return VStack(alignment: .leading, spacing: 10) {
            Text("📢 전체 회원 공지 & 푸시 알림 발송")
                .font(.system(size: 15, weight: .bold))
                .foregroundColor(BaldongTheme.textPrimary)
            Text("작성된 공지는 실시간 알림 서버에 저장되며, 공지 이력 및 푸시 알림으로 전달됩니다.")
                .font(.system(size: 11.5))
                .foregroundColor(BaldongTheme.textSecondary)

            VStack(alignment: .leading, spacing: 4) {
                Text("공지 제목")
                    .font(.system(size: 11.5, weight: .bold))
                    .foregroundColor(BaldongTheme.textBody)
                TextField("예: 🐾 [발자국동행] 봄철 심장사상충 예방접종 이벤트 안내", text: $broadcastTitle)
                    .font(.system(size: 13))
                    .padding(10)
                    .background(BaldongTheme.softCardBg)
                    .cornerRadius(10)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(Color(hex: 0xCBD5E1), lineWidth: 1))
            }

            VStack(alignment: .leading, spacing: 4) {
                Text("공지 내용")
                    .font(.system(size: 11.5, weight: .bold))
                    .foregroundColor(BaldongTheme.textBody)
                TextEditor(text: $broadcastBody)
                    .font(.system(size: 13))
                    .frame(minHeight: 96)
                    .padding(6)
                    .scrollContentBackground(.hidden)
                    .background(BaldongTheme.softCardBg)
                    .cornerRadius(10)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(Color(hex: 0xCBD5E1), lineWidth: 1))
            }

            Button {
                let title = broadcastTitle.trimmingCharacters(in: .whitespacesAndNewlines)
                let body = broadcastBody.trimmingCharacters(in: .whitespacesAndNewlines)
                guard !title.isEmpty, !body.isEmpty else { return }
                isSendingBroadcast = true
                BaldongKeyboardHelper.dismiss()
                FirebaseSyncService.shared.sendFcmBroadcastNotification(
                    title: title,
                    body: body,
                    targetAudience: "전체 가입 회원 (\(store.adminMembers.count)명)"
                ) { ok in
                    DispatchQueue.main.async {
                        isSendingBroadcast = false
                        if ok {
                            broadcastTitle = ""
                            broadcastBody = ""
                            store.showToast("📢 전체 공지/푸시 발송이 서버에 정상 등록되었습니다!")
                        } else {
                            store.showToast("❌ 공지 전송 실패: 네트워크 또는 관리자 권한을 확인해 주세요.")
                        }
                    }
                }
            } label: {
                Text(isSendingBroadcast ? "전송 중..." : "🚀 전체 회원 공지/푸시 발송하기")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 12)
                    .background(canSend ? BaldongTheme.accentSky : Color(hex: 0x94A3B8))
                    .cornerRadius(10)
            }
            .disabled(!canSend)
            .buttonStyle(.plain)
        }
        .padding(16)
        .background(Color.white)
        .cornerRadius(14)
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(Color(hex: 0xE2E8F0), lineWidth: 1))
    }

    private func emptyBox(_ message: String) -> some View {
        HStack {
            Text(message)
                .font(.system(size: 12))
                .foregroundColor(.gray)
            Spacer()
        }
        .padding(20)
        .background(Color.white)
        .cornerRadius(12)
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color(hex: 0xE2E8F0), lineWidth: 1))
    }

    // MARK: - 포맷 헬퍼 (Android 1:1)
    private static func parseWonAmount(_ priceText: String) -> Int {
        if let regex = try? NSRegularExpression(pattern: #"([\d,]+)\s*원"#),
           let match = regex.firstMatch(in: priceText, range: NSRange(priceText.startIndex..., in: priceText)),
           let r1 = Range(match.range(at: 1), in: priceText) {
            return Int(priceText[r1].replacingOccurrences(of: ",", with: "")) ?? 0
        }
        return 0
    }

    private static func formatAdminTimestamp(_ millis: Int64) -> String {
        guard millis > 0 else { return "-" }
        let df = DateFormatter()
        df.locale = Locale(identifier: "ko_KR")
        df.dateFormat = "MM/dd HH:mm"
        return df.string(from: Date(timeIntervalSince1970: Double(millis) / 1000.0))
    }
}

// MARK: - 💳 정산 완료 / 100% 환불 취소 실반영 시트 (Android AlertDialog 1:1)
private struct AdminOrderSettleRefundSheet: View {
    @Environment(\.dismiss) private var dismiss
    let order: BookingItem
    let onDone: (Bool, String) -> Void

    @State private var isProcessing: Bool = false

    private var isAlreadyRefundedOrCancelled: Bool {
        let up = order.dispatchStatus.uppercased()
        return up == "REFUNDED" || up == "CANCELLED" || order.status.contains("환불") || order.status.contains("취소")
    }

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 14) {
                Text("\(order.petName) · \(order.hospitalName)")
                    .font(.headline)
                    .foregroundColor(BaldongTheme.textPrimary)
                Text("결제 내역: \(order.estimatedPrice)")
                    .font(.subheadline)
                    .foregroundColor(Color(hex: 0x475569))

                if isAlreadyRefundedOrCancelled {
                    Text("⚠️ 이미 취소 또는 환불 처리된 주문입니다. 중복 포인트 환원을 방지하기 위해 환불 취소 버튼이 비활성화되었습니다.")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.accentRed)
                        .padding(10)
                        .background(BaldongTheme.softRedBg)
                        .cornerRadius(10)
                } else {
                    Text("원하시는 처리 방식을 선택하면 Firestore 서버에 즉시 반영되며, 환불 취소 시 사용된 포인트도 자동 환원됩니다.")
                        .font(.caption)
                        .foregroundColor(BaldongTheme.textSecondary)
                }

                HStack(spacing: 10) {
                    Button {
                        isProcessing = true
                        FirebaseSyncService.shared.adminSettleOrRefundOrder(order: order, isRefund: false) { ok, msg in
                            DispatchQueue.main.async {
                                isProcessing = false
                                onDone(ok, msg)
                                dismiss()
                            }
                        }
                    } label: {
                        Text("✅ 정산 완료")
                            .font(.system(size: 13, weight: .bold))
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 12)
                            .background((isAlreadyRefundedOrCancelled || isProcessing) ? Color(hex: 0x94A3B8) : BaldongTheme.accentGreen)
                            .cornerRadius(10)
                    }
                    .disabled(isAlreadyRefundedOrCancelled || isProcessing)
                    .buttonStyle(.plain)

                    Button {
                        isProcessing = true
                        FirebaseSyncService.shared.adminSettleOrRefundOrder(order: order, isRefund: true) { ok, msg in
                            DispatchQueue.main.async {
                                isProcessing = false
                                onDone(ok, msg)
                                dismiss()
                            }
                        }
                    } label: {
                        Text(isAlreadyRefundedOrCancelled ? "환불 완료됨" : "↩️ 환불 취소")
                            .font(.system(size: 13, weight: .bold))
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 12)
                            .background((isAlreadyRefundedOrCancelled || isProcessing) ? Color(hex: 0x94A3B8) : BaldongTheme.accentAmber)
                            .cornerRadius(10)
                    }
                    .disabled(isAlreadyRefundedOrCancelled || isProcessing)
                    .buttonStyle(.plain)
                }

                Spacer()
            }
            .padding(18)
            .navigationTitle("💳 정산 완료 / 환불 취소")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
        }
    }
}

// MARK: - 💰 회원 포인트 직접 지급/차감 시트 (Android AlertDialog 1:1)
private struct AdminMemberPointsSheet: View {
    @Environment(\.dismiss) private var dismiss
    let member: AdminCloudUser
    let onDone: (Bool, String) -> Void

    @State private var isDeductMode: Bool = false
    @State private var amountInput: String = ""
    @State private var reasonInput: String = "관리자 특별 포인트 조정"
    @State private var isSaving: Bool = false

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 12) {
                Text("현재 보유: \(BaldongTheme.formatPoints(member.points))")
                    .font(.subheadline.bold())
                    .foregroundColor(BaldongTheme.accentSky)

                Picker("조정 유형", selection: $isDeductMode) {
                    Text("➕ 지급").tag(false)
                    Text("➖ 차감").tag(true)
                }
                .pickerStyle(.segmented)

                VStack(alignment: .leading, spacing: 4) {
                    Text(isDeductMode ? "차감할 포인트 (숫자만 입력, 예: 1000)" : "지급할 포인트 (숫자만 입력, 예: 5000)")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.textBody)
                    TextField("숫자 입력", text: $amountInput)
                        .keyboardType(.numberPad)
                        .textFieldStyle(.roundedBorder)
                }

                VStack(alignment: .leading, spacing: 4) {
                    Text("지급/차감 사유")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.textBody)
                    TextField("관리자 특별 포인트 조정", text: $reasonInput)
                        .textFieldStyle(.roundedBorder)
                }

                Button {
                    let digits = amountInput.filter { $0.isNumber }
                    let rawNum = Int(digits) ?? 0
                    guard rawNum > 0 else {
                        onDone(false, "0보다 큰 숫자를 입력해 주세요.")
                        return
                    }
                    let delta = isDeductMode ? -abs(rawNum) : rawNum
                    let cleanReason = reasonInput.trimmingCharacters(in: .whitespacesAndNewlines)
                    isSaving = true
                    BaldongKeyboardHelper.dismiss()
                    FirebaseSyncService.shared.adminAdjustUserPointsInCloud(
                        targetDocId: member.docId,
                        deltaPoints: delta,
                        reasonTitle: cleanReason.isEmpty ? "관리자 포인트 조정" : cleanReason
                    ) { ok, newPts in
                        DispatchQueue.main.async {
                            isSaving = false
                            if ok {
                                onDone(true, "✅ [\(member.name)]님 포인트 반영 완료! (보유: \(BaldongTheme.formatPoints(newPts)))")
                                dismiss()
                            } else {
                                onDone(false, "포인트 반영 실패 (권한/네트워크 확인)")
                            }
                        }
                    }
                } label: {
                    Text(isSaving ? "반영 중..." : (isDeductMode ? "차감 적용" : "지급 적용"))
                        .font(.system(size: 14, weight: .bold))
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                        .background(isDeductMode ? BaldongTheme.accentRed : BaldongTheme.accentSky)
                        .cornerRadius(10)
                }
                .disabled(isSaving)
                .buttonStyle(.plain)

                Spacer()
            }
            .padding(18)
            .baldongKeyboardDoneToolbar()
            .navigationTitle("💰 [\(member.name)] 포인트 조정")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("취소") { dismiss() }
                }
            }
        }
    }
}
