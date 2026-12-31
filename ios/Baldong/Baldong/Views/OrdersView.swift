import SwiftUI
import UIKit
import WebKit
import CoreLocation

// MARK: - 탭 1: 예약 내역 / 실시간 한국어 지도 추적 / 리포트 (Android BookingHistoryScreen 100% 동일)
struct OrdersView: View {
    @EnvironmentObject var store: BaldongAppStore

    @State private var selectedFilter: Int = 0 // 0: 진행 중, 1: 이전 예약/진료 리포트
    @State private var liveMapOrder: BookingItem? = nil
    @State private var chatOrder: BookingItem? = nil
    @State private var editOrderTarget: BookingItem? = nil
    @State private var cancelOrderTarget: BookingItem? = nil
    @State private var receiptOrder: BookingItem? = nil
    @State private var proxyConsentOrder: BookingItem? = nil
    @State private var bodycamOrder: BookingItem? = nil
    @State private var sharePayload: ShareSheetPayload? = nil
    @State private var timelineOrder: BookingItem? = nil
    @State private var signatureOrder: BookingItem? = nil
    @State private var albumOrder: BookingItem? = nil
    @State private var insuranceOrder: BookingItem? = nil
    @State private var extraFeePaymentOrder: BookingItem? = nil

    var body: some View {
        applySecondarySheets(to: applyPrimarySheets(to: mainOrdersContent))
    }

    @ViewBuilder
    private var mainOrdersContent: some View {
        let allMine = store.myOrders
        let activeList = allMine.filter { !$0.isCompleted && !$0.isCancelled }
        let pastList = allMine.filter { $0.isCompleted || $0.isCancelled }
        let displayedList = selectedFilter == 0 ? activeList : pastList

        VStack(spacing: 0) {
            // 상단 필터 칩 2개
            HStack(spacing: 8) {
                filterChip(title: "🟢 진행 중인 예약 (\(activeList.count))", isSelected: selectedFilter == 0) {
                    selectedFilter = 0
                }
                filterChip(title: "📋 이전 예약 / 리포트 (\(pastList.count))", isSelected: selectedFilter == 1) {
                    selectedFilter = 1
                }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .background(BaldongTheme.background)

            if displayedList.isEmpty {
                VStack {
                    Spacer()
                    VStack(spacing: 12) {
                        Text(selectedFilter == 0 ? "📅" : "📋")
                            .font(.system(size: 48))
                        Text(selectedFilter == 0 ? "진행 중인 예약 내역이 없습니다." : "이전 예약 및 진료 리포트 내역이 없습니다.")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text(selectedFilter == 0
                             ? "홈 화면에서 '병원 진료 동행' 또는 '긴급 출동'을 신청하시면 이곳에서 픽업 드라이버 정보와 실시간 이동 위치를 확인하실 수 있습니다."
                             : "완료된 진료 동행의 수의사 소견서, 영수증, 안전 귀가 리포트가 이곳에 보관됩니다.")
                            .font(.system(size: 12))
                            .foregroundColor(.gray)
                            .multilineTextAlignment(.center)
                            .lineSpacing(3)

                        Button {
                            store.selectedTab = .home
                            store.openBooking(trim: .reserved)
                        } label: {
                            Text("🏥 진료 동행 예약하러 가기")
                                .font(.system(size: 13, weight: .bold))
                                .padding(.horizontal, 18)
                                .padding(.vertical, 11)
                                .background(BaldongTheme.accentSky)
                                .foregroundColor(.white)
                                .cornerRadius(10)
                        }
                        .padding(.top, 4)
                    }
                    .padding(24)
                    .frame(maxWidth: .infinity)
                    .background(Color.white)
                    .cornerRadius(16)
                    .overlay(RoundedRectangle(cornerRadius: 16).stroke(BaldongTheme.warmBrown, lineWidth: 1))
                    .padding(.horizontal, 16)
                    Spacer()
                }
                .frame(maxWidth: .infinity)
                .background(BaldongTheme.background)
            } else {
                ScrollView {
                    LazyVStack(spacing: 12) {
                        ForEach(displayedList) { order in
                            orderCard(order)
                        }
                    }
                    .padding(.horizontal, 16)
                    .padding(.bottom, 24)
                }
                .background(BaldongTheme.background)
            }
        }
    }

    private func applyPrimarySheets<Content: View>(to content: Content) -> some View {
        content
            .sheet(item: $liveMapOrder) { order in
                LiveGuardGpsMapSheet(order: order)
                    .environmentObject(store)
            }
            .sheet(item: $chatOrder) { order in
                OrderChatSheet(
                    order: order,
                    isDriver: false,
                    senderName: store.profile.ownerName.isEmpty ? "보호자님" : store.profile.ownerName
                )
            }
            .sheet(item: $editOrderTarget) { order in
                EditBookingSheet(order: order) { updated in
                    store.editOrder(updated)
                }
                .environmentObject(store)
            }
            .sheet(item: $receiptOrder) { order in
                DigitalReceiptSheet(order: store.liveOrder(for: order.id) ?? order)
            }
            .sheet(item: $proxyConsentOrder) { order in
                ProxyConsentSheet(order: order)
            }
            .sheet(item: $bodycamOrder) { order in
                BodycamInfoSheet(order: store.liveOrder(for: order.id) ?? order)
                    .environmentObject(store)
            }
            .sheet(item: $timelineOrder) { order in
                TimelineProgressSheet(order: store.liveOrder(for: order.id) ?? order)
            }
    }

    private func applySecondarySheets<Content: View>(to content: Content) -> some View {
        content
            .sheet(item: $signatureOrder) { order in
                PetHandOffSignatureSheet(order: store.liveOrder(for: order.id) ?? order) { signerName in
                    store.saveHandOffSignature(order: order, signerName: signerName)
                }
            }
            .sheet(item: $albumOrder) { order in
                CareAlbumShareSheet(order: store.liveOrder(for: order.id) ?? order)
            }
            .sheet(item: $insuranceOrder) { order in
                PetInsuranceClaimSheet(
                    order: store.liveOrder(for: order.id) ?? order,
                    ownerName: store.profile.ownerName,
                    ownerPhone: store.profile.ownerPhone,
                    petName: order.petName
                )
            }
            .sheet(item: $sharePayload) { payload in
                ShareSheet(items: payload.items)
            }
            .sheet(item: $extraFeePaymentOrder) { order in
                PaymentGatewaySheet(
                    orderName: "발자국동행 추가 요금 (\(order.petName) · \(order.extraFeeReason.isEmpty ? "현장 초과 정산" : order.extraFeeReason))",
                    amount: order.extraFeeAmount,
                    customerName: order.ownerName.isEmpty ? "보호자님" : order.ownerName,
                    selectedMethod: "💙 토스페이",
                    onPaymentSuccess: { result in
                        store.completeExtraFeePayment(
                            order: order,
                            paymentKey: result.paymentKey,
                            amount: order.extraFeeAmount
                        )
                        extraFeePaymentOrder = nil
                    },
                    onPaymentFail: { err in
                        store.showToast("추가 요금 결제가 취소/실패되었습니다: \(err)")
                        extraFeePaymentOrder = nil
                    }
                )
            }
            .sheet(item: $cancelOrderTarget) { order in
                CancelOrderConfirmationSheet(order: order) { reason in
                    store.cancelOrder(order, reason: reason)
                    cancelOrderTarget = nil
                }
            }
    }

    private func filterChip(title: String, isSelected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: 12, weight: .bold))
                .lineLimit(1)
                .minimumScaleFactor(0.85)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 10)
                .background(isSelected ? BaldongTheme.accentSky : BaldongTheme.surface)
                .foregroundColor(isSelected ? .white : BaldongTheme.textPrimary)
                .cornerRadius(10)
                .overlay(
                    RoundedRectangle(cornerRadius: 10)
                        .stroke(isSelected ? BaldongTheme.accentSkyDark : BaldongTheme.warmBrown, lineWidth: 1)
                )
        }
    }

    // MARK: - 👨‍✈️ 담당 가드 신뢰 프로필 카드
    private func guardTrustProfileCard(for order: BookingItem) -> some View {
        let g = AuthSecurityHelper.resolveGuardForBooking(
            assignedGuardName: order.assignedGuardName,
            vehicleInfo: order.vehicleInfo
        )
        let tripCount = store.verifiedTripCount(for: g.name)
        return VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 10) {
                Circle()
                    .fill(BaldongTheme.accentSky)
                    .frame(width: 40, height: 40)
                    .overlay(
                        Text(String(g.name.prefix(1)))
                            .font(.system(size: 16, weight: .heavy))
                            .foregroundColor(.white)
                    )
                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 5) {
                        Text(g.name)
                            .font(.system(size: 13.5, weight: .heavy))
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text("✓ 신원·자격 인증")
                            .font(.system(size: 9.5, weight: .bold))
                            .foregroundColor(BaldongTheme.accentGreenDark)
                            .padding(.horizontal, 5)
                            .padding(.vertical, 2)
                            .background(BaldongTheme.softGreenBg)
                            .cornerRadius(5)
                    }
                    Text("★ 4.9 · 누적 안심 동행 \(tripCount)회 · \(g.vehicleLabel)")
                        .font(.system(size: 11, weight: .medium))
                        .foregroundColor(BaldongTheme.accentSkyDark)
                        .lineLimit(1)
                }
                Spacer(minLength: 4)
                Button {
                    PhoneDialHelper.dial(g.phone)
                } label: {
                    Text("📞 직통")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(.white)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 7)
                        .background(BaldongTheme.accentSky)
                        .cornerRadius(9)
                }
            }

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(["🐾 동물운송업 정식 등록", "🩺 응급처치 수료", "📹 실시간 바디캠 착용", "🔒 도어락 자동 파기"], id: \.self) { badge in
                        Text(badge)
                            .font(.system(size: 10, weight: .semibold))
                            .foregroundColor(BaldongTheme.accentSkyDark)
                            .padding(.horizontal, 7)
                            .padding(.vertical, 3)
                            .background(Color.white)
                            .cornerRadius(7)
                            .overlay(RoundedRectangle(cornerRadius: 7).stroke(BaldongTheme.softSkyBorder, lineWidth: 0.8))
                    }
                }
            }
        }
        .padding(11)
        .background(BaldongTheme.softSkyBg)
        .cornerRadius(12)
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.softSkyBorder, lineWidth: 1))
    }

    // MARK: - 💳 보호자 현장 추가 요금 결제 요청 배너
    private func extraFeeBanner(for order: BookingItem) -> some View {
        Group {
            if order.extraFeePaid {
                VStack(alignment: .leading, spacing: 2) {
                    Text("✅ 추가 요금 \(BaldongTheme.formatWon(order.extraFeeAmount)) 결제 완료")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.accentGreenDark)
                    if !order.extraFeeReason.isEmpty {
                        Text(order.extraFeeReason)
                            .font(.caption2)
                            .foregroundColor(BaldongTheme.accentTealDark)
                    }
                }
                .padding(10)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(BaldongTheme.softGreenBg)
                .cornerRadius(10)
                .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softGreenBorder, lineWidth: 1))
            } else {
                VStack(alignment: .leading, spacing: 8) {
                    HStack {
                        Text("💳 현장 추가 요금 결제 요청")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.accentAmber)
                        Spacer()
                        Text(BaldongTheme.formatWon(order.extraFeeAmount))
                            .font(.system(size: 14.5, weight: .heavy))
                            .foregroundColor(BaldongTheme.accentRed)
                    }
                    Text(order.extraFeeReason.isEmpty ? "기본 대기 30분 초과 또는 왕복 거리 추가 정산" : order.extraFeeReason)
                        .font(.caption2)
                        .foregroundColor(BaldongTheme.textSecondary)
                    Button {
                        extraFeePaymentOrder = order
                    } label: {
                        Text("💳 추가 요금 \(BaldongTheme.formatWon(order.extraFeeAmount)) 바로 결제하기")
                            .font(.caption.bold())
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 9)
                            .background(BaldongTheme.accentAmber)
                            .foregroundColor(.white)
                            .cornerRadius(9)
                    }
                }
                .padding(11)
                .background(BaldongTheme.softAmberBg)
                .cornerRadius(12)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.accentAmber, lineWidth: 1.4))
            }
        }
    }

    // MARK: - 예약 오더 카드 (Android BookingHistoryScreen 카드 1:1 매칭 + 한국어 Leaflet 지도 내장)
    private func orderCard(_ order: BookingItem) -> some View {
        let isFreeCancelable = BookingPricingEngine.isFreeCancellationAllowed(order: order)
        let isEmergency = order.serviceType.contains("응급") || order.serviceTrim.contains("긴급")
        let matchedHospital = store.findHospital(named: order.hospitalName)
        let mapCenterLat = matchedHospital?.lat ?? store.currentUserLat
        let mapCenterLng = matchedHospital?.lng ?? store.currentUserLng
        let isAccepted = order.dispatchStatus.uppercased() == "ACCEPTED" || order.dispatchStatus.contains("수락")

        return VStack(alignment: .leading, spacing: 10) {
            // 1. 상단 배지 헤더 (Android: 좌측 serviceType 배지 + 우측 초록 status)
            HStack {
                Text(order.serviceType)
                    .font(.system(size: 11, weight: .bold))
                    .foregroundColor(isEmergency ? Color(hex: 0xE11D48) : BaldongTheme.accentSky)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .background(isEmergency ? Color(hex: 0xFFE4E6) : Color(hex: 0xE0F2FE))
                    .cornerRadius(6)

                Spacer()

                Text(order.status)
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(order.isCancelled ? BaldongTheme.accentRed : BaldongTheme.accentGreen)
                    .lineLimit(1)
            }

            Divider()

            // 2. 아이 + 보호자 + 방문병원 헤더 (Android 1:1)
            HStack(alignment: .center, spacing: 8) {
                Text(order.species.contains("고양이") ? "🐱" : "🐶")
                    .font(.system(size: 22))
                VStack(alignment: .leading, spacing: 2) {
                    Text("\(order.petName) (보호자: \(order.ownerName))")
                        .font(.system(size: 15, weight: .bold))
                        .foregroundColor(BaldongTheme.textPrimary)
                        .lineLimit(1)
                    Text("방문병원: \(order.hospitalName)")
                        .font(.system(size: 13, weight: .medium))
                        .foregroundColor(BaldongTheme.textBody)
                        .lineLimit(1)
                }
                Spacer()
            }

            // 3. 상세 예약 정보 박스 (#F8FAFC — Android 1:1)
            VStack(alignment: .leading, spacing: 4) {
                Text("⏰ 예약 시간: \(order.time)")
                    .font(.system(size: 12, weight: .medium))
                    .foregroundColor(BaldongTheme.accentSlate)
                Text("🚙 배차 차량: \(order.vehicleInfo)")
                    .font(.system(size: 12, weight: .medium))
                    .foregroundColor(BaldongTheme.accentSky)
                if !order.pickupAddress.isEmpty {
                    Text("📍 픽업 주소: \(order.pickupAddress)")
                        .font(.system(size: 12))
                        .foregroundColor(BaldongTheme.accentSlate)
                        .lineLimit(2)
                }
                if order.estimatedRoundTripKm > 0 {
                    Text("🛣️ 왕복 예상 거리: 약 \(String(format: "%.1f", order.estimatedRoundTripKm))km")
                        .font(.system(size: 11.5, weight: .bold))
                        .foregroundColor(BaldongTheme.accentSkyDark)
                }
                HStack {
                    Text("💳 결제 금액")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(BaldongTheme.accentSlate)
                    Spacer()
                    Text(order.estimatedPrice)
                        .font(.system(size: 12.5, weight: .heavy))
                        .foregroundColor(BaldongTheme.accentAmber)
                }
                if !order.symptomNote.isEmpty {
                    Text("📋 전달 사항: \(order.symptomNote)")
                        .font(.system(size: 11.5))
                        .foregroundColor(.gray)
                        .lineLimit(3)
                }
            }
            .padding(10)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(BaldongTheme.softCardBg)
            .cornerRadius(8)

            Divider()

            // 배차 승낙 / 대기 / 거절 상태 배너 (Android 1:1)
            if !order.isCompleted && !order.isCancelled {
                if !order.dispatchRejectReason.isEmpty {
                    Text("⚠️ 배차 조정 안내: \(order.dispatchRejectReason)")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.accentRedDark)
                        .padding(9)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(BaldongTheme.softRedBg)
                        .cornerRadius(9)
                        .overlay(RoundedRectangle(cornerRadius: 9).stroke(BaldongTheme.softRedBorder, lineWidth: 1))
                } else if isAccepted {
                    let gName = order.assignedGuardName.isEmpty ? "전담 수석가드" : order.assignedGuardName
                    Text("✅ 가드 배차 승낙 완료 · \(gName)님이 안전 동행을 준비 중입니다.")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.accentGreenDark)
                        .padding(9)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(BaldongTheme.softGreenBg)
                        .cornerRadius(9)
                        .overlay(RoundedRectangle(cornerRadius: 9).stroke(BaldongTheme.softGreenBorder, lineWidth: 1))
                }

                // 👨‍✈️ 담당 가드 신뢰 프로필 카드 (신원·자격 인증 / 누적 건수 / 평점 / 직통 통화)
                if isAccepted || !order.assignedGuardName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    guardTrustProfileCard(for: order)
                }

                // 💳 현장 초과 대기·거리 추가 요금 인앱 결제 요청 배너
                if order.extraFeeAmount > 0 {
                    extraFeeBanner(for: order)
                }

                // ✅ 실시간 한국어 Leaflet 미니 지도 (예약 즉시 지도 확인 가능!)
                ZStack(alignment: .bottomTrailing) {
                    BaldongLeafletMapView(
                        bookedHospitalName: order.hospitalName,
                        homeLat: nil,
                        homeLng: nil,
                        homeAddress: order.pickupAddress,
                        centerLat: mapCenterLat,
                        centerLng: mapCenterLng,
                        zoomLevel: 13,
                        filterMode: .all,
                        showFilterBar: false
                    )
                    .frame(height: 175)
                    .cornerRadius(12)
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.softSkyBorder, lineWidth: 1))

                    Button {
                        liveMapOrder = order
                    } label: {
                        Text("🗺️ 전체화면 지도 열기 ↗")
                            .font(.caption2.bold())
                            .padding(.horizontal, 10)
                            .padding(.vertical, 6)
                            .background(BaldongTheme.textPrimary.opacity(0.88))
                            .foregroundColor(.white)
                            .cornerRadius(14)
                    }
                    .padding(8)
                }

                // ✅ Android 시그니처 민트(#2DD4BF) + 다크 텍스트(#0F172A) 실시간 위치 확인 버튼
                Button {
                    liveMapOrder = order
                } label: {
                    HStack {
                        Image(systemName: "location.fill")
                        Text("🚘 담당 가드 실시간 위치 확인")
                            .font(.subheadline.bold())
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 12)
                    .background(BaldongTheme.accentMint)
                    .foregroundColor(BaldongTheme.textPrimary)
                    .cornerRadius(11)
                }

                CareCarClimateAndCountdownBanner(order: order)

                // ✅ 핵심 실시간 3열 아웃라인 버튼: 바디캠 / 안심톡 / 가족공유 (Android 1:1)
                HStack(spacing: 6) {
                    outlinedActionBtn("📹 바디캠", border: BaldongTheme.accentSky, fg: BaldongTheme.accentSkyDark) {
                        bodycamOrder = order
                    }
                    outlinedActionBtn("💬 안심톡", border: BaldongTheme.accentGreen, fg: BaldongTheme.accentGreenDark) {
                        chatOrder = order
                    }
                    outlinedActionBtn("👨‍👩‍👧‍👦 가족공유", border: BaldongTheme.accentTealDark, fg: BaldongTheme.accentTealDark) {
                        let link = order.familyTrackingURLString
                        UIPasteboard.general.string = link
                        sharePayload = ShareSheetPayload(items: ["🐾 [발자국동행 실시간 안심 위치 공유]\n\(order.petName) · \(order.hospitalName)\n실시간 이동 현황 확인: \(link)"])
                    }
                }

                // ✅ 동행 상세 다이얼로그 3종
                HStack(spacing: 6) {
                    miniActionBtn("📍 타임라인", bg: BaldongTheme.softSkyBg, fg: BaldongTheme.accentSkyDark) {
                        timelineOrder = order
                    }
                    miniActionBtn(order.handoffSignatureName.isEmpty ? "✍️ 인계 서명" : "✅ 서명 완료", bg: BaldongTheme.softGreenBg, fg: BaldongTheme.accentGreenDark) {
                        signatureOrder = order
                    }
                    miniActionBtn("🖼️ 케어 앨범", bg: BaldongTheme.softAmberBg, fg: BaldongTheme.accentAmberDark) {
                        albumOrder = order
                    }
                }

                // ✅ Android 인디고 위임장 확인 버튼
                Button {
                    proxyConsentOrder = order
                } label: {
                    Text("📋 동물병원 대리 수속 위임장 · 진료비 승인서 확인")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(Color(hex: 0xEEF2FF))
                        .foregroundColor(Color(hex: 0x3730A3))
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(Color(hex: 0x4338CA), lineWidth: 1))
                }

                // ✅ Android 레드 무료 취소/변경 박스
                if isFreeCancelable {
                    VStack(alignment: .leading, spacing: 8) {
                        Text("⏳ 가드 배차 승낙 대기 중 · 배차 확정 전 100% 무료 변경/취소")
                            .font(.caption2.bold())
                            .foregroundColor(BaldongTheme.accentRedDark)

                        HStack(spacing: 8) {
                            Button {
                                editOrderTarget = order
                            } label: {
                                Text("✏️ 시간·병원 변경")
                                    .font(.caption.bold())
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 9)
                                    .background(Color.white)
                                    .foregroundColor(BaldongTheme.accentSkyDark)
                                    .cornerRadius(9)
                                    .overlay(RoundedRectangle(cornerRadius: 9).stroke(BaldongTheme.accentSky, lineWidth: 1))
                            }

                            Button {
                                cancelOrderTarget = order
                            } label: {
                                Text("🗑️ 예약 취소/삭제")
                                    .font(.caption.bold())
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 9)
                                    .background(BaldongTheme.accentRed)
                                    .foregroundColor(.white)
                                    .cornerRadius(9)
                            }
                        }
                    }
                    .padding(10)
                    .background(BaldongTheme.softRedBg)
                    .cornerRadius(11)
                    .overlay(RoundedRectangle(cornerRadius: 11).stroke(BaldongTheme.softRedBorder, lineWidth: 1))
                }
            } else {
                Divider()
                // 완료 / 취소 오더: 디지털 영수증, 1초 재예약, 2주 뒤 재진 예약
                HStack(spacing: 6) {
                    miniActionBtn("🧾 영수증·리포트", bg: BaldongTheme.softSkyBg, fg: BaldongTheme.accentSkyDark) {
                        receiptOrder = order
                    }
                    miniActionBtn("⚡ 1초 재예약", bg: BaldongTheme.softGreenBg, fg: BaldongTheme.accentGreenDark) {
                        let prefill = QuickBookingPrefill(
                            hospitalName: order.hospitalName,
                            pickupAddress: order.pickupAddress,
                            symptomNote: order.symptomNote,
                            trim: ServiceTrim.from(raw: order.serviceTrim),
                            bannerMessage: "⚡ [1초 재예약] 이전 병원·주소·증상이 자동 입력되었습니다."
                        )
                        store.openBooking(trim: prefill.trim, prefill: prefill)
                    }
                    miniActionBtn("📅 2주뒤 재진", bg: BaldongTheme.softAmberBg, fg: BaldongTheme.accentAmberDark) {
                        let prefill = QuickBookingPrefill(
                            hospitalName: order.hospitalName,
                            pickupAddress: order.pickupAddress,
                            symptomNote: "[2주 뒤 재진 예약] \(order.symptomNote)",
                            trim: .reserved,
                            bannerMessage: "📅 [2주 뒤 재진] 정기 재진 일정으로 자동 세팅되었습니다."
                        )
                        store.openBooking(trim: .reserved, prefill: prefill)
                    }
                }
                HStack(spacing: 6) {
                    miniActionBtn("🖼️ 케어 앨범 공유", bg: BaldongTheme.softOrangeBg, fg: BaldongTheme.accentOrange) {
                        albumOrder = order
                    }
                    miniActionBtn("🛡️ 펫보험 PDF 청구", bg: BaldongTheme.softSkyBg, fg: BaldongTheme.accentSkyDark) {
                        insuranceOrder = order
                    }
                }
            }
        }
        .baldongCard()
    }

    private func outlinedActionBtn(_ title: String, border: Color, fg: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(.caption.bold())
                .frame(maxWidth: .infinity)
                .padding(.vertical, 10)
                .background(Color.white)
                .foregroundColor(fg)
                .cornerRadius(10)
                .overlay(RoundedRectangle(cornerRadius: 10).stroke(border, lineWidth: 1))
        }
    }

    private func miniActionBtn(_ title: String, bg: Color, fg: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(.caption.bold())
                .frame(maxWidth: .infinity)
                .padding(.vertical, 9)
                .background(bg)
                .foregroundColor(fg)
                .cornerRadius(9)
        }
    }
}

// MARK: - 예약 무료 취소 확인 시트 (SwiftUI 타입체커 안전 분리)
private struct CancelOrderConfirmationSheet: View {
    let order: BookingItem
    let onConfirmCancel: (String) -> Void
    @Environment(\.dismiss) private var dismiss

    @State private var selectedReason: String = "단순 일정 변경"

    private let reasons = [
        "단순 일정 변경",
        "병원 예약이 변경/취소됨",
        "보호자 직접 이동 가능",
        "다른 서비스 트림으로 재예약 예정"
    ]

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 14) {
                Text("[\(order.petName)] \(order.hospitalName) 예약을 취소하시겠습니까?")
                    .font(.headline)
                    .foregroundColor(BaldongTheme.textPrimary)

                if order.usedPoints > 0 {
                    Text("💰 사용하신 포인트 \(BaldongTheme.formatPoints(order.usedPoints))는 취소 즉시 100% 환원됩니다.")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.accentGreenDark)
                        .padding(10)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(BaldongTheme.softGreenBg)
                        .cornerRadius(10)
                }

                Text("취소 사유 선택")
                    .font(.caption.bold())
                    .foregroundColor(BaldongTheme.textSecondary)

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
                        .background(sel ? BaldongTheme.softRedBg : BaldongTheme.surface)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(sel ? BaldongTheme.accentRed : BaldongTheme.border, lineWidth: 1))
                    }
                }

                Spacer()

                Button {
                    onConfirmCancel(selectedReason)
                } label: {
                    Text("🗑️ 무료 취소 확정하기")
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
            .navigationTitle("예약 무료 취소")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
        }
    }
}

// MARK: - 담당 가드 실시간 GPS 위치 시트 (Android LiveGpsMapDialog 100% 동일: 다크 헤더 + 한국어 Leaflet 지도)
struct LiveGuardGpsMapSheet: View {
    @EnvironmentObject var store: BaldongAppStore
    @Environment(\.dismiss) private var dismiss
    let order: BookingItem

    @State private var guardLoc: GuardLiveLocation
    @State private var pickupLat: Double? = nil
    @State private var pickupLng: Double? = nil
    @State private var centerLat: Double = 35.1576
    @State private var centerLng: Double = 129.0591
    @State private var zoomLevel: Int = 14
    @State private var hasAppliedInitialGuardFocus: Bool = false
    @State private var sharePayload: ShareSheetPayload? = nil
    @State private var pickupGeocoder = CLGeocoder()

    init(order: BookingItem) {
        self.order = order
        let initialName = order.assignedGuardName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? "전담 케어 가드 (배정 대기)"
            : order.assignedGuardName
        let initialPlate = order.vehicleInfo.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? "발동 케어카"
            : order.vehicleInfo
        self._guardLoc = State(initialValue: GuardLiveLocation(
            id: "ray_care_car",
            guardName: initialName,
            carPlate: initialPlate,
            lat: 35.1576,
            lng: 129.0591,
            isOnline: false,
            status: "⏳ 실시간 GPS 위치 수신 중...",
            updatedAt: Int64(Date().timeIntervalSince1970 * 1000)
        ))
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                // ✅ Android 동일: 다크 슬레이트 실시간 관제 헤더
                HStack(alignment: .center, spacing: 10) {
                    VStack(alignment: .leading, spacing: 3) {
                        HStack(spacing: 6) {
                            Text("👨‍✈️ 지정 배차: \(guardLoc.guardName)")
                                .font(.subheadline.bold())
                                .foregroundColor(.white)
                            Text(guardLoc.isOnline ? "🟢 LIVE" : "⏳ 대기")
                                .font(.system(size: 10, weight: .heavy))
                                .padding(.horizontal, 6)
                                .padding(.vertical, 2)
                                .background(guardLoc.isOnline ? BaldongTheme.accentGreen : BaldongTheme.accentSlate)
                                .foregroundColor(.white)
                                .cornerRadius(6)
                        }
                        Text("🏡 \(order.pickupAddress) ➔ 🏥 \(order.hospitalName)")
                            .font(.caption2)
                            .foregroundColor(Color(hex: 0xCBD5E1))
                            .lineLimit(1)
                    }
                    Spacer()
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .background(BaldongTheme.textPrimary)

                // ✅ Android guard_map.html 그대로 로드한 한국어 Leaflet 실시간 지도
                BaldongLeafletMapView(
                    bookedHospitalName: order.hospitalName,
                    homeLat: pickupLat,
                    homeLng: pickupLng,
                    homeAddress: order.pickupAddress,
                    guardLat: guardLoc.lat,
                    guardLng: guardLoc.lng,
                    centerLat: centerLat,
                    centerLng: centerLng,
                    zoomLevel: zoomLevel,
                    filterMode: .all,
                    showFilterBar: true
                )
                .frame(maxHeight: .infinity)

                // 하단 안심 통화 & 가족 공유 카드
                VStack(alignment: .leading, spacing: 8) {
                    HStack {
                        Text(guardLoc.status)
                            .font(.caption.bold())
                            .padding(.horizontal, 8)
                            .padding(.vertical, 4)
                            .background(guardLoc.isOnline ? BaldongTheme.softGreenBg : BaldongTheme.softSlateBg)
                            .foregroundColor(guardLoc.isOnline ? BaldongTheme.accentGreenDark : BaldongTheme.textSecondary)
                            .cornerRadius(8)
                        Spacer()
                        Button("📍 가드 위치 중심") {
                            centerLat = guardLoc.lat
                            centerLng = guardLoc.lng
                            zoomLevel = 15
                        }
                        .font(.caption.bold())
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                        .background(BaldongTheme.softSkyBg)
                        .foregroundColor(BaldongTheme.accentSkyDark)
                        .cornerRadius(8)
                    }

                    Text("🚘 \(guardLoc.guardName) · \(guardLoc.carPlate)")
                        .font(.subheadline.bold())
                        .foregroundColor(BaldongTheme.textPrimary)

                    HStack(spacing: 8) {
                        Button {
                            let resolved = AuthSecurityHelper.resolveGuardForBooking(
                                assignedGuardName: order.assignedGuardName,
                                vehicleInfo: order.vehicleInfo
                            )
                            PhoneDialHelper.dial(resolved.phone)
                        } label: {
                            Text("📞 담당 가드 직통 안심 통화")
                                .font(.caption.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                                .background(BaldongTheme.accentGreen)
                                .foregroundColor(.white)
                                .cornerRadius(10)
                        }

                        Button {
                            let link = order.familyTrackingURLString
                            UIPasteboard.general.string = link
                            sharePayload = ShareSheetPayload(items: ["🐾 [발자국동행 실시간 위치 공유]\n\(order.petName) · \(order.hospitalName)\n실시간 확인: \(link)"])
                        } label: {
                            Text("👨‍👩‍👧‍👦 가족 링크 공유")
                                .font(.caption.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                                .background(BaldongTheme.accentTealDark)
                                .foregroundColor(.white)
                                .cornerRadius(10)
                        }
                    }
                }
                .padding(14)
                .background(BaldongTheme.surface)
            }
            .navigationTitle("🚘 가드 실시간 위치 관제")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
            .sheet(item: $sharePayload) { payload in
                ShareSheet(items: payload.items)
            }
            .onAppear {
                if let h = store.findHospital(named: order.hospitalName) {
                    centerLat = h.lat
                    centerLng = h.lng
                } else {
                    centerLat = store.currentUserLat
                    centerLng = store.currentUserLng
                }
                let cleanedPickup = order.pickupAddress
                    .replacingOccurrences(of: #"\[[^\]]+\]"#, with: "", options: .regularExpression)
                    .trimmingCharacters(in: .whitespacesAndNewlines)
                if !cleanedPickup.isEmpty {
                    pickupGeocoder.geocodeAddressString(cleanedPickup) { placemarks, _ in
                        if let coord = placemarks?.first?.location?.coordinate {
                            DispatchQueue.main.async {
                                self.pickupLat = coord.latitude
                                self.pickupLng = coord.longitude
                            }
                        }
                    }
                }
                FirebaseSyncService.shared.listenToGuardGps(guardName: order.assignedGuardName) { loc in
                    DispatchQueue.main.async {
                        self.guardLoc = loc
                        // 최초 가드 GPS 수신 시 1회만 카메라 자동 이동 (이후 4초 주기 패닝 초기화 방지)
                        if !self.hasAppliedInitialGuardFocus {
                            self.hasAppliedInitialGuardFocus = true
                            self.centerLat = loc.lat
                            self.centerLng = loc.lng
                        }
                    }
                }
            }
            .onDisappear {
                pickupGeocoder.cancelGeocode()
                FirebaseSyncService.shared.detachGuardGpsListener()
            }
        }
    }
}

// MARK: - 1:1 가드 안심톡 채팅 시트 (보호자 & 가드 공용, orders/{orderId}/chats 100% 동기화)
struct OrderChatSheet: View {
    @Environment(\.dismiss) private var dismiss
    let order: BookingItem
    let isDriver: Bool
    let senderName: String

    @State private var messages: [ChatMessage] = []
    @State private var inputText: String = ""

    private let quickTemplatesDriver = [
        "픽업 장소로 출발했습니다! 🚘",
        "안전하게 아이 픽업 완료했습니다. 🐾",
        "병원 도착하여 접수 진행 중입니다. 🏥",
        "진료 마치고 귀가 출발합니다! 🏠"
    ]

    private let quickTemplatesOwner = [
        "공동현관 비밀번호 전달드려요.",
        "아이 이동장 현관 앞에 준비해 두었습니다.",
        "진료 후 수의사 소견 전달 부탁드려요! 🙏"
    ]

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                // 상단 요약 바
                HStack {
                    Text("🏥 \(order.hospitalName) · \(order.petName)")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.textPrimary)
                    Spacer()
                    Text(order.status)
                        .font(.caption2.bold())
                        .foregroundColor(BaldongTheme.accentSkyDark)
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 8)
                .background(BaldongTheme.softSkyBg)

                ScrollViewReader { proxy in
                    ScrollView {
                        LazyVStack(spacing: 10) {
                            if messages.isEmpty {
                                Text("💬 담당 가드와 실시간 1:1 안심 대화를 시작해 보세요.\n사진·진료 상황·픽업 안내가 실시간 동기화됩니다.")
                                    .font(.caption)
                                    .foregroundColor(BaldongTheme.textSecondary)
                                    .multilineTextAlignment(.center)
                                    .padding(.top, 40)
                            }
                            ForEach(messages) { msg in
                                let isMine = msg.isDriver == isDriver
                                HStack {
                                    if isMine { Spacer(minLength: 50) }
                                    VStack(alignment: isMine ? .trailing : .leading, spacing: 3) {
                                        Text(msg.senderName)
                                            .font(.caption2.bold())
                                            .foregroundColor(BaldongTheme.textSecondary)
                                        if !msg.photoUri.isEmpty {
                                            BaldongCloudImageView(uri: msg.photoUri, contentMode: .fill, cornerRadius: 12)
                                                .frame(width: 210, height: 165)
                                                .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.border, lineWidth: 1))
                                        }
                                        Text(msg.messageText)
                                            .font(.subheadline)
                                            .padding(.horizontal, 12)
                                            .padding(.vertical, 9)
                                            .background(isMine ? BaldongTheme.accentSky : BaldongTheme.surface)
                                            .foregroundColor(isMine ? .white : BaldongTheme.textPrimary)
                                            .cornerRadius(14)
                                            .overlay(
                                                RoundedRectangle(cornerRadius: 14)
                                                    .stroke(isMine ? Color.clear : BaldongTheme.border, lineWidth: 1)
                                            )
                                        Text(msg.timestamp)
                                            .font(.system(size: 10))
                                            .foregroundColor(BaldongTheme.textSecondary)
                                    }
                                    if !isMine { Spacer(minLength: 50) }
                                }
                                .id(msg.id)
                            }
                        }
                        .padding(14)
                    }
                    .background(BaldongTheme.background)
                    .onChange(of: messages.count) { _ in
                        if let lastId = messages.last?.id {
                            withAnimation {
                                proxy.scrollTo(lastId, anchor: .bottom)
                            }
                        }
                    }
                }

                // 빠른 문구 칩
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 6) {
                        ForEach(isDriver ? quickTemplatesDriver : quickTemplatesOwner, id: \.self) { tpl in
                            Button {
                                sendText(tpl)
                            } label: {
                                Text(tpl)
                                    .font(.caption2.bold())
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    .background(BaldongTheme.surface)
                                    .foregroundColor(BaldongTheme.textPrimary)
                                    .cornerRadius(12)
                                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.border, lineWidth: 1))
                            }
                        }
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 6)
                }
                .background(BaldongTheme.background)

                // 입력창 + 사진 첨부/촬영
                VStack(spacing: 6) {
                    HStack {
                        BaldongPhotoPickerButton(
                            title: "사진 첨부",
                            maxDimension: 800,
                            maxCharLength: 110_000,
                            showCameraButton: true,
                            tintColor: BaldongTheme.accentSky
                        ) { dataUri in
                            let caption = inputText.trimmingCharacters(in: .whitespacesAndNewlines)
                            inputText = ""
                            sendText(caption.isEmpty ? "📷 사진을 전송했습니다." : caption, photoUri: dataUri)
                        }
                        Spacer()
                        Text("실시간 클라우드 사진 전송")
                            .font(.caption2)
                            .foregroundColor(BaldongTheme.textSecondary)
                    }
                    HStack(spacing: 8) {
                    TextField("메시지를 입력하세요...", text: $inputText)
                        .padding(10)
                        .background(BaldongTheme.softCardBg)
                        .cornerRadius(12)
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.border, lineWidth: 1))

                    Button {
                        let trimmed = inputText.trimmingCharacters(in: .whitespacesAndNewlines)
                        guard !trimmed.isEmpty else { return }
                        inputText = ""
                        sendText(trimmed)
                    } label: {
                        Text("전송")
                            .font(.subheadline.bold())
                            .padding(.horizontal, 14)
                            .padding(.vertical, 10)
                            .background(BaldongTheme.accentSky)
                            .foregroundColor(.white)
                            .cornerRadius(12)
                    }
                    }
                }
                .padding(10)
                .background(BaldongTheme.surface)
            }
            .navigationTitle("💬 1:1 안심 톡")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
            .onAppear {
                FirebaseSyncService.shared.listenToChats(orderId: order.id) { list in
                    DispatchQueue.main.async {
                        self.messages = list
                    }
                }
            }
            .onDisappear {
                FirebaseSyncService.shared.detachChatListener()
            }
        }
    }

    private func sendText(_ text: String, photoUri: String = "") {
        let rawTrim = text.trimmingCharacters(in: .whitespacesAndNewlines)
        let trimmed = String((rawTrim.isEmpty && !photoUri.isEmpty ? "📷 사진을 전송했습니다." : rawTrim).prefix(1000))
        guard !trimmed.isEmpty else { return }
        let msg = ChatMessage(
            id: "\(Int64(Date().timeIntervalSince1970 * 1000))_\(UUID().uuidString.prefix(4))",
            senderName: senderName,
            isDriver: isDriver,
            messageText: trimmed,
            timestamp: BaldongDateFormatters.timeHM(),
            photoUri: String(photoUri.prefix(145000))
        )
        messages.append(msg)
        FirebaseSyncService.shared.sendChatMessage(orderId: order.id, message: msg) { ok in
            if !ok {
                DispatchQueue.main.async {
                    if let idx = self.messages.firstIndex(where: { $0.id == msg.id }) {
                        self.messages[idx].messageText = "⚠️ [전송 실패] \(trimmed)"
                    }
                }
            }
        }
    }
}

// MARK: - 예약 수정 시트
struct EditBookingSheet: View {
    @EnvironmentObject var store: BaldongAppStore
    @Environment(\.dismiss) private var dismiss

    let order: BookingItem
    let onSave: (BookingItem) -> Void

    @State private var hospitalName: String = ""
    @State private var timeText: String = ""
    @State private var pickupAddress: String = ""
    @State private var symptomNote: String = ""
    @State private var showHospitalPicker: Bool = false
    @State private var showPostalSearch: Bool = false

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    VStack(alignment: .leading, spacing: 6) {
                        Text("목적지 병원")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.textSecondary)
                        Button {
                            showHospitalPicker = true
                        } label: {
                            HStack {
                                Text(hospitalName.isEmpty ? "병원 선택" : hospitalName)
                                    .font(.subheadline.bold())
                                    .foregroundColor(BaldongTheme.textPrimary)
                                Spacer()
                                Image(systemName: "chevron.right")
                                    .foregroundColor(BaldongTheme.textSecondary)
                            }
                            .padding(12)
                            .background(BaldongTheme.surface)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.warmBrown, lineWidth: 1))
                        }
                    }

                    VStack(alignment: .leading, spacing: 6) {
                        Text("예약 일시")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.textSecondary)
                        TextField("예: 2026-04-15 14:00", text: $timeText)
                            .padding(10)
                            .background(BaldongTheme.surface)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.warmBrown, lineWidth: 1))
                    }

                    VStack(alignment: .leading, spacing: 6) {
                        HStack {
                            Text("픽업 주소")
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.textSecondary)
                            Spacer()
                            Button("🔍 도로명 주소 검색") {
                                showPostalSearch = true
                            }
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.accentSkyDark)
                        }
                        TextField("픽업 도로명 주소", text: $pickupAddress)
                            .padding(10)
                            .background(BaldongTheme.surface)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.warmBrown, lineWidth: 1))
                    }

                    VStack(alignment: .leading, spacing: 6) {
                        Text("증상 / 요청사항")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.textSecondary)
                        TextEditor(text: $symptomNote)
                            .frame(minHeight: 80)
                            .padding(6)
                            .background(BaldongTheme.surface)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.warmBrown, lineWidth: 1))
                    }

                    Button {
                        let live = store.liveOrder(for: order.id) ?? order
                        guard BookingPricingEngine.isFreeCancellationAllowed(order: live) else {
                            store.showToast("⚠️ 이미 가드가 배차를 수락하여 예약을 수정할 수 없습니다.")
                            dismiss()
                            return
                        }
                        let cleanHospital = String(hospitalName.trimmingCharacters(in: .whitespacesAndNewlines).prefix(120))
                        let cleanTime = String(timeText.trimmingCharacters(in: .whitespacesAndNewlines).prefix(60))
                        let cleanPickup = String(pickupAddress.trimmingCharacters(in: .whitespacesAndNewlines).prefix(240))
                        let cleanNote = String(symptomNote.trimmingCharacters(in: .whitespacesAndNewlines).prefix(1000))
                        var updated = live
                        updated.hospitalName = cleanHospital.isEmpty ? live.hospitalName : cleanHospital
                        updated.time = cleanTime.isEmpty ? live.time : cleanTime
                        updated.pickupAddress = cleanPickup.isEmpty ? live.pickupAddress : cleanPickup
                        updated.symptomNote = cleanNote
                        updated.updatedAt = Int64(Date().timeIntervalSince1970 * 1000)
                        if !cleanPickup.isEmpty && store.profile.pickupAddress.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                            store.profile.pickupAddress = cleanPickup
                            store.saveProfile(syncCloud: true, syncAddressFields: true)
                        }
                        onSave(updated)
                        dismiss()
                    } label: {
                        Text("✏️ 수정 내용 저장")
                            .font(.headline)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 14)
                            .background(BaldongTheme.accentSky)
                            .foregroundColor(.white)
                            .cornerRadius(12)
                    }
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("✏️ 예약 정보 수정")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
            .onAppear {
                hospitalName = order.hospitalName
                timeText = order.time
                pickupAddress = order.pickupAddress
                symptomNote = order.symptomNote
            }
            .sheet(isPresented: $showHospitalPicker) {
                HospitalPickerSheet(hospitals: store.hospitals, selectedHospitalName: hospitalName) { h in
                    hospitalName = h.name
                }
            }
            .sheet(isPresented: $showPostalSearch) {
                PostalCodeSearchSheet { zone, fullAddr in
                    pickupAddress = zone.isEmpty ? fullAddr : "[\(zone)] \(fullAddr)"
                }
            }
        }
    }
}

// MARK: - 디지털 영수증 & 진료 리포트 시트
struct DigitalReceiptSheet: View {
    @Environment(\.dismiss) private var dismiss
    let order: BookingItem
    @State private var showInsuranceSheet = false
    @State private var showAlbumSheet = false
    @State private var showTransparentReceipt = false

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    VStack(alignment: .leading, spacing: 6) {
                        Text("🧾 발자국동행 디지털 케어 리포트")
                            .font(.headline)
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text("오더 번호: \(order.id)")
                            .font(.caption.monospaced())
                            .foregroundColor(BaldongTheme.textSecondary)
                        Divider()
                        row("반려동물", "\(order.petName) (\(order.species))")
                        row("이용 병원", order.hospitalName)
                        row("이용 일시", order.time)
                        row("서비스 유형", order.serviceTrim)
                        row("담당 가드", order.assignedGuardName.isEmpty ? "배정 대기" : order.assignedGuardName)
                        row("최종 상태", order.status)
                        row("결제 금액", order.estimatedPrice)
                        if order.waitingPackageHours > 0 {
                            let pkgFee = BookingPricingEngine.waitingPackagePrice(for: order.waitingPackageHours)
                            row("대기시간 패키지", "총 \(order.waitingPackageHours)시간 (+\(BaldongTheme.formatWon(pkgFee)))")
                        }
                        if order.distanceSurcharge > 0 {
                            let kmSuffix = order.estimatedRoundTripKm > 0 ? String(format: " (왕복 약 %.1fkm)", order.estimatedRoundTripKm) : ""
                            row("이동 거리 초과\(kmSuffix)", "+\(BaldongTheme.formatWon(order.distanceSurcharge))")
                        }
                        if order.usedPoints > 0 {
                            row("사용 포인트", "-\(BaldongTheme.formatPoints(order.usedPoints))")
                        }
                    }
                    .baldongCard()

                    VStack(alignment: .leading, spacing: 8) {
                        Text("🩺 수의사 진료 소견 & 처방전 요약")
                            .font(.subheadline.bold())
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text(order.doctorNote.isEmpty ? "진료 완료 후 담당 가드가 수의사 소견 및 처방 안내를 이곳에 기록해 드립니다." : order.doctorNote)
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textBody)
                        if !order.prescription.isEmpty {
                            Divider()
                            Text("💊 처방/복약 안내: \(order.prescription)")
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.accentTealDark)
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .baldongCard()

                    if !order.receiptImageUris.isEmpty {
                        VStack(alignment: .leading, spacing: 8) {
                            Text("🧾 첨부 병원 영수증 사진 (\(order.receiptImageUris.count)장 · 탭하여 확대)")
                                .font(.subheadline.bold())
                                .foregroundColor(BaldongTheme.textPrimary)
                            LazyVGrid(columns: [GridItem(.adaptive(minimum: 95), spacing: 8)], spacing: 8) {
                                ForEach(order.receiptImageUris.indices, id: \.self) { idx in
                                    BaldongCloudImageView(uri: order.receiptImageUris[idx], contentMode: .fill, cornerRadius: 10)
                                        .frame(height: 95)
                                }
                            }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .baldongCard(borderColor: BaldongTheme.softSkyBorder)
                    }

                    if !order.prescriptionImageUris.isEmpty {
                        VStack(alignment: .leading, spacing: 8) {
                            Text("💊 첨부 처방전·진료기록 사진 (\(order.prescriptionImageUris.count)장 · 탭하여 확대)")
                                .font(.subheadline.bold())
                                .foregroundColor(BaldongTheme.textPrimary)
                            LazyVGrid(columns: [GridItem(.adaptive(minimum: 95), spacing: 8)], spacing: 8) {
                                ForEach(order.prescriptionImageUris.indices, id: \.self) { idx in
                                    BaldongCloudImageView(uri: order.prescriptionImageUris[idx], contentMode: .fill, cornerRadius: 10)
                                        .frame(height: 95)
                                }
                            }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .baldongCard(borderColor: BaldongTheme.softGreenBorder)
                    }

                    Button {
                        showTransparentReceipt = true
                    } label: {
                        Text("🧾 카카오내비 투명 정산 영수증 (항목별 상세)")
                            .font(.caption.bold())
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 12)
                            .background(Color(red: 0.098, green: 0.098, blue: 0.098))
                            .foregroundColor(Color(red: 0.996, green: 0.898, blue: 0.0))
                            .cornerRadius(10)
                    }

                    HStack(spacing: 8) {
                        Button {
                            showInsuranceSheet = true
                        } label: {
                            Text("🛡️ 펫보험 PDF 청구")
                                .font(.caption.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                                .background(BaldongTheme.accentSky)
                                .foregroundColor(.white)
                                .cornerRadius(10)
                        }
                        Button {
                            showAlbumSheet = true
                        } label: {
                            Text("🖼️ 케어 앨범 공유")
                                .font(.caption.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                                .background(BaldongTheme.accentOrange)
                                .foregroundColor(.white)
                                .cornerRadius(10)
                        }
                    }
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("🧾 영수증 / 진료 리포트")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
            .sheet(isPresented: $showInsuranceSheet) {
                PetInsuranceClaimSheet(
                    order: order,
                    ownerName: order.ownerName,
                    ownerPhone: order.ownerPhone,
                    petName: order.petName
                )
            }
            .sheet(isPresented: $showAlbumSheet) {
                CareAlbumShareSheet(order: order)
            }
            .sheet(isPresented: $showTransparentReceipt) {
                TransparentSettlementReceiptSheet(booking: order)
            }
        }
    }

    private func row(_ k: String, _ v: String) -> some View {
        HStack(alignment: .top) {
            Text(k)
                .font(.caption)
                .foregroundColor(BaldongTheme.textSecondary)
                .frame(width: 82, alignment: .leading)
            Text(v)
                .font(.caption.bold())
                .foregroundColor(BaldongTheme.textPrimary)
            Spacer()
        }
    }
}

// MARK: - 대리 수속 위임장 확인 시트
private struct ProxyConsentSheet: View {
    @Environment(\.dismiss) private var dismiss
    let order: BookingItem

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    Text("📋 동물병원 대리 수속·진료 동행 위임장")
                        .font(.headline)
                        .foregroundColor(BaldongTheme.textPrimary)

                    Text("""
                    본 보호자(\(order.ownerName))는 (주)위드파우 발자국동행 소속 전담 케어 가드에게 아래 반려동물의 병원 픽업, 접수 수속, 기본 진료 동행 및 수납 대행을 위임합니다.

                    • 반려동물: \(order.petName) (\(order.species))
                    • 지정 병원: \(order.hospitalName)
                    • 진료비 사전 승인 한도: \(order.vetFeeApprovalLimit.isEmpty ? "현장 통화 후 승인" : order.vetFeeApprovalLimit)
                    • 동의 여부: \(order.proxyConsentAgreed ? "✅ 전자 서명 동의 완료" : "현장 확인 예정")
                    """)
                    .font(.caption)
                    .foregroundColor(BaldongTheme.textBody)
                    .lineSpacing(4)
                }
                .baldongCard()
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("대리 수속 위임장")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
        }
    }
}

// MARK: - YouTube Live WKWebView 인라인 플레이어 (Error 153 방지 Referer + Safari UA + 인라인 비디오 강제 활성화)
private struct YouTubeInlineWebView: UIViewRepresentable {
    let embedUrl: String
    let sourceKind: YouTubeStreamHelper.StreamSourceKind
    let reloadNonce: Int
    @Binding var isLoading: Bool
    @Binding var loadErrorMessage: String?

    func makeCoordinator() -> Coordinator {
        Coordinator(parent: self)
    }

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.allowsInlineMediaPlayback = true
        config.allowsPictureInPictureMediaPlayback = true
        config.mediaTypesRequiringUserActionForPlayback = []
        config.defaultWebpagePreferences.allowsContentJavaScript = true
        config.defaultWebpagePreferences.preferredContentMode = .mobile
        config.applicationNameForUserAgent = "Version/17.4 Mobile/15E148 Safari/604.1"

        let webView = WKWebView(frame: CGRect(x: 0, y: 0, width: 360, height: 300), configuration: config)
        webView.navigationDelegate = context.coordinator
        webView.uiDelegate = context.coordinator
        webView.backgroundColor = .black
        webView.isOpaque = true
        webView.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        webView.scrollView.isScrollEnabled = (sourceKind == .directWebUrl)
        webView.scrollView.backgroundColor = .black
        webView.scrollView.contentInsetAdjustmentBehavior = .never
        loadEmbed(in: webView, coordinator: context.coordinator)
        return webView
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {
        context.coordinator.parent = self
        uiView.scrollView.isScrollEnabled = (sourceKind == .directWebUrl)
        let targetKey = "\(sourceKind)|\(embedUrl)#\(reloadNonce)"
        if context.coordinator.lastLoadedKey != targetKey {
            loadEmbed(in: uiView, coordinator: context.coordinator)
        }
    }

    static func dismantleUIView(_ uiView: WKWebView, coordinator: Coordinator) {
        uiView.navigationDelegate = nil
        uiView.uiDelegate = nil
        uiView.stopLoading()
        uiView.loadHTMLString("", baseURL: nil)
    }

    fileprivate func loadEmbed(in webView: WKWebView, coordinator: Coordinator) {
        let targetKey = "\(sourceKind)|\(embedUrl)#\(reloadNonce)"
        coordinator.lastLoadedKey = targetKey
        DispatchQueue.main.async {
            self.isLoading = true
            self.loadErrorMessage = nil
        }

        if sourceKind == .directWebUrl, let directURL = URL(string: embedUrl) {
            // @handle/live 등 일반 웹 URL은 X-Frame-Options 차단을 피하기 위해 iframe 없이 직접 로드
            var req = URLRequest(url: directURL)
            req.setValue("\(YouTubeStreamHelper.embedBaseOrigin)/", forHTTPHeaderField: "Referer")
            webView.load(req)
        } else {
            let html = YouTubeStreamHelper.buildEmbedIframeHTML(embedUrl: embedUrl)
            let base = URL(string: "\(YouTubeStreamHelper.embedBaseOrigin)/")
            webView.loadHTMLString(html, baseURL: base)
        }
    }

    final class Coordinator: NSObject, WKNavigationDelegate, WKUIDelegate {
        var parent: YouTubeInlineWebView
        var lastLoadedKey: String = ""

        init(parent: YouTubeInlineWebView) {
            self.parent = parent
        }

        func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
            DispatchQueue.main.async {
                self.parent.isLoading = false
                self.parent.loadErrorMessage = nil
            }
        }

        func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
            let nsErr = error as NSError
            if nsErr.code == NSURLErrorCancelled { return }
            DispatchQueue.main.async {
                self.parent.isLoading = false
                self.parent.loadErrorMessage = "영상을 불러오지 못했습니다. 새로고침하거나 '유튜브 크게 보기'를 눌러주세요."
            }
        }

        func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
            let nsErr = error as NSError
            if nsErr.code == NSURLErrorCancelled { return }
            DispatchQueue.main.async {
                self.parent.isLoading = false
                self.parent.loadErrorMessage = "유튜브 스트림 연결에 실패했습니다. 네트워크 확인 후 다시 시도해 주세요."
            }
        }

        func webViewWebContentProcessDidTerminate(_ webView: WKWebView) {
            lastLoadedKey = ""
            parent.loadEmbed(in: webView, coordinator: self)
        }

        func webView(
            _ webView: WKWebView,
            decidePolicyFor navigationAction: WKNavigationAction,
            decisionHandler: @escaping (WKNavigationActionPolicy) -> Void
        ) {
            guard let url = navigationAction.request.url else {
                decisionHandler(.allow)
                return
            }
            let scheme = url.scheme?.lowercased() ?? ""
            if scheme == "about" || scheme == "data" || scheme == "blob" {
                decisionHandler(.allow)
                return
            }
            if scheme != "https" && scheme != "http" {
                decisionHandler(.cancel)
                return
            }
            // iframe 내부 서브프레임(유튜브 플레이어·동의·CDN)은 모두 허용
            if let targetFrame = navigationAction.targetFrame, !targetFrame.isMainFrame {
                decisionHandler(.allow)
                return
            }
            let host = url.host?.lowercased() ?? ""
            let directHost = URL(string: parent.embedUrl)?.host?.lowercased()
            let isAllowedHost = host == "baldong.com" || host.hasSuffix(".baldong.com")
                || host == "youtube.com" || host.hasSuffix(".youtube.com")
                || host == "youtu.be"
                || host == "youtube-nocookie.com" || host.hasSuffix(".youtube-nocookie.com")
                || host.hasSuffix(".googlevideo.com")
                || host == "ytimg.com" || host.hasSuffix(".ytimg.com")
                || host == "twitch.tv" || host.hasSuffix(".twitch.tv")
                || (parent.sourceKind == .directWebUrl && directHost != nil && host == directHost)
            if isAllowedHost {
                // 임베드 플레이어 내부에서 유튜브 원본 페이지 링크를 직접 탭한 경우 외부 유튜브 앱/사파리로 열기
                if parent.sourceKind != .directWebUrl,
                   navigationAction.navigationType == .linkActivated,
                   (host.contains("youtube.com") || host == "youtu.be"),
                   !url.path.hasPrefix("/embed/") {
                    UIApplication.shared.open(url)
                    decisionHandler(.cancel)
                    return
                }
                decisionHandler(.allow)
            } else {
                if navigationAction.navigationType == .linkActivated {
                    UIApplication.shared.open(url)
                }
                decisionHandler(.cancel)
            }
        }

        func webView(
            _ webView: WKWebView,
            createWebViewWith configuration: WKWebViewConfiguration,
            for navigationAction: WKNavigationAction,
            windowFeatures: WKWindowFeatures
        ) -> WKWebView? {
            if let url = navigationAction.request.url,
               let scheme = url.scheme?.lowercased(),
               (scheme == "https" || scheme == "http") {
                UIApplication.shared.open(url)
            }
            return nil
        }
    }
}

// MARK: - 바디캠 실시간 유튜브 라이브 & 안전 녹화 안내 시트 (Android BodycamStreamDialog 1:1)
struct BodycamInfoSheet: View {
    @Environment(\.dismiss) private var dismiss
    @EnvironmentObject var store: BaldongAppStore
    let order: BookingItem
    @State private var reloadNonce: Int = 0
    @State private var isPlayerLoading: Bool = false
    @State private var playerErrorMessage: String? = nil
    @State private var fallbackGuardLiveUrl: String = ""

    private var liveOrder: BookingItem {
        store.liveOrder(for: order.id) ?? order
    }

    private var effectiveBodycamUrl: String {
        let direct = liveOrder.bodycamLiveUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        if !direct.isEmpty { return direct }
        if !liveOrder.isCompleted && !liveOrder.isCancelled {
            return fallbackGuardLiveUrl
        }
        return ""
    }

    private var resolved: YouTubeStreamHelper.ResolvedStreamPlayback {
        YouTubeStreamHelper.resolvePlayback(effectiveBodycamUrl)
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 14) {
                    // 1. 실시간 유튜브 바디캠 상태 바 + 플레이어 (WKWebView 위 오버레이/클리핑 0%)
                    VStack(spacing: 0) {
                        HStack {
                            HStack(spacing: 5) {
                                Circle()
                                    .fill(resolved.embedUrl.isEmpty ? Color.orange : Color.red)
                                    .frame(width: 7, height: 7)
                                Text(resolved.embedUrl.isEmpty ? "STANDBY" : "LIVE · YouTube")
                                    .font(.system(size: 10.5, weight: .bold))
                                    .foregroundColor(.white)
                            }
                            Spacer()
                            Text(resolved.displayLabel)
                                .font(.system(size: 10.5, weight: .semibold))
                                .foregroundColor(Color.white.opacity(0.75))
                                .lineLimit(1)
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 7)
                        .background(Color(hex: 0x0F172A))

                        if !resolved.embedUrl.isEmpty {
                            ZStack {
                                YouTubeInlineWebView(
                                    embedUrl: resolved.embedUrl,
                                    sourceKind: resolved.kind,
                                    reloadNonce: reloadNonce,
                                    isLoading: $isPlayerLoading,
                                    loadErrorMessage: $playerErrorMessage
                                )
                                .frame(height: 300)
                                .frame(maxWidth: .infinity)

                                if isPlayerLoading {
                                    VStack(spacing: 8) {
                                        ProgressView()
                                            .tint(.white)
                                        Text("유튜브 실시간 바디캠 연결 중...")
                                            .font(.caption.bold())
                                            .foregroundColor(.white.opacity(0.9))
                                    }
                                    .padding(14)
                                    .background(Color.black.opacity(0.65))
                                    .cornerRadius(10)
                                    .allowsHitTesting(false)
                                }
                            }
                            if let errMsg = playerErrorMessage {
                                Text("⚠️ \(errMsg)")
                                    .font(.caption2.bold())
                                    .foregroundColor(.white)
                                    .frame(maxWidth: .infinity, alignment: .leading)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 7)
                                    .background(Color(hex: 0x991B1B))
                            }
                        } else {
                            VStack(spacing: 10) {
                                Text("📹")
                                    .font(.system(size: 44))
                                Text("YouTube 바디캠 송출 대기 중")
                                    .font(.system(size: 15, weight: .heavy))
                                    .foregroundColor(.white)
                                Text("담당 가드가 픽업 후 앱에서 유튜브 바디캠 송출을 시작하면\n이 화면에서 실시간 영상이 자동으로 재생됩니다.")
                                    .font(.caption)
                                    .foregroundColor(Color.white.opacity(0.72))
                                    .multilineTextAlignment(.center)
                                    .padding(.horizontal, 16)
                            }
                            .frame(maxWidth: .infinity)
                            .frame(height: 260)
                            .background(Color(hex: 0x0F172A))
                        }
                    }
                    .background(Color.black)
                    .overlay(
                        Rectangle()
                            .stroke(BaldongTheme.accentSky, lineWidth: 1)
                    )

                    // 2. 인앱 영상 새로고침 + 유튜브 앱/사파리 크게 보기 버튼
                    HStack(spacing: 8) {
                        if !resolved.embedUrl.isEmpty {
                            Button {
                                reloadNonce += 1
                                refreshFallbackLiveUrlIfNeeded()
                            } label: {
                                Text("🔄 영상 새로고침")
                                    .font(.subheadline.bold())
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 13)
                                    .background(Color.white)
                                    .foregroundColor(BaldongTheme.textPrimary)
                                    .cornerRadius(12)
                                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.border, lineWidth: 1))
                            }
                        } else if !liveOrder.isCompleted && !liveOrder.isCancelled {
                            Button {
                                refreshFallbackLiveUrlIfNeeded()
                            } label: {
                                Text("🔄 방송 연결 확인")
                                    .font(.subheadline.bold())
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 13)
                                    .background(Color.white)
                                    .foregroundColor(BaldongTheme.textPrimary)
                                    .cornerRadius(12)
                                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.border, lineWidth: 1))
                            }
                        }

                        if !resolved.externalWatchUrl.isEmpty,
                           let url = URL(string: resolved.externalWatchUrl),
                           let scheme = url.scheme?.lowercased(),
                           (scheme == "https" || scheme == "http") {
                            Button {
                                UIApplication.shared.open(url)
                            } label: {
                                Text("▶ 유튜브 크게 보기")
                                    .font(.subheadline.bold())
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 13)
                                    .background(BaldongTheme.accentRed)
                                    .foregroundColor(.white)
                                    .cornerRadius(12)
                            }
                        }
                    }

                    // 3. 안심 케어 & 차량 정보 카드
                    VStack(alignment: .leading, spacing: 6) {
                        Text("🐾 \(liveOrder.petName) · \(liveOrder.hospitalName)")
                            .font(.subheadline.bold())
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text("• 이송 차량: \(liveOrder.vehicleInfo.isEmpty ? "발동 케어카 (펫전용차)" : liveOrder.vehicleInfo)")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)
                        Text("• 담당 가드: \(liveOrder.assignedGuardName.isEmpty ? "전담 케어가드" : liveOrder.assignedGuardName)")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)
                        Text("• 보안 안내: 픽업부터 병원 진료·귀가까지 바디캠 관제 영상이 안전 보관됩니다.")
                            .font(.caption2)
                            .foregroundColor(BaldongTheme.accentSkyDark)
                        Text("• 실내 안내: 병원 진료실 내부 촬영은 병원 방침 및 수의사 동의에 따라 이송 과정 중심으로 진행됩니다.")
                            .font(.caption2.bold())
                            .foregroundColor(BaldongTheme.accentAmberDark)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(12)
                    .background(BaldongTheme.softCardBg)
                    .cornerRadius(12)

                    Button {
                        PhoneDialHelper.dial(AuthSecurityHelper.officialSupportPhone)
                    } label: {
                        Text("📞 안심 관제센터 문의 (\(AuthSecurityHelper.officialSupportPhone))")
                            .font(.subheadline.bold())
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 13)
                            .background(BaldongTheme.accentSky)
                            .foregroundColor(.white)
                            .cornerRadius(12)
                    }
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("📹 실시간 바디캠 관제")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
            .onAppear {
                refreshFallbackLiveUrlIfNeeded()
            }
        }
    }

    private func refreshFallbackLiveUrlIfNeeded() {
        let direct = liveOrder.bodycamLiveUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        guard direct.isEmpty, !liveOrder.isCompleted, !liveOrder.isCancelled else { return }
        FirebaseSyncService.shared.fetchGuardLiveBodycamUrl(guardName: liveOrder.assignedGuardName) { url in
            let clean = url.trimmingCharacters(in: .whitespacesAndNewlines)
            DispatchQueue.main.async {
                fallbackGuardLiveUrl = clean
            }
        }
    }
}

// MARK: - iOS 시스템 공유 시트 래퍼
struct ShareSheetPayload: Identifiable {
    let id = UUID()
    let items: [Any]
}

struct ShareSheet: UIViewControllerRepresentable {
    let items: [Any]

    func makeUIViewController(context: Context) -> UIActivityViewController {
        let controller = UIActivityViewController(activityItems: items, applicationActivities: nil)
        if let popover = controller.popoverPresentationController {
            let scene = UIApplication.shared.connectedScenes.first as? UIWindowScene
            let rootView = scene?.windows.first(where: { $0.isKeyWindow })?.rootViewController?.view
            popover.sourceView = rootView
            if let bounds = rootView?.bounds {
                popover.sourceRect = CGRect(x: bounds.midX, y: bounds.midY, width: 0, height: 0)
            }
            popover.permittedArrowDirections = []
        }
        return controller
    }

    func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
}
