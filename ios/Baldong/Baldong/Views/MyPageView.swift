import SwiftUI
import UIKit
import UserNotifications

// MARK: - 탭 3: 마이페이지 (Android MyPageAndRewardScreens.kt MyPageScreen 1:1 완전 일치)
struct MyPageView: View {
    private enum ProfileField: Hashable {
        case ownerName, ownerPhone, pickupAddress, detailAddress
    }

    @EnvironmentObject var store: BaldongAppStore
    @Environment(\.scenePhase) private var scenePhase
    @FocusState private var focusedField: ProfileField?

    @State private var isTabActive: Bool = false
    @State private var ownerName: String = ""
    @State private var ownerPhone: String = ""
    @State private var pickupAddress: String = ""
    @State private var detailAddress: String = ""

    @State private var isEditingProfile: Bool = false
    @State private var showAddressSearch: Bool = false
    @State private var showPointHistory: Bool = false
    @State private var showCouponWallet: Bool = false
    @State private var showEventRewards: Bool = false
    @State private var showTermsInfo: Bool = false
    @State private var showLogoutConfirm: Bool = false
    @State private var showDeleteConfirm: Bool = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                // 1. 👤 프로필 및 회원 정보 설정 (Android Card 1 1:1)
                profileAndAddressCard

                // 2. 💳 안심 결제 수단 안내 (🔒 보안 준수 — Android Card 2 1:1)
                paymentPolicyCard

                // 3. 💰 내 계정 적립 포인트 (골드 배너 + 1년 소멸 고지 — Android Card 3 1:1)
                pointsWalletCard

                // 4. 🎧 발자국동행 고객센터 (Android Card 4 1:1)
                customerServiceCard

                // 5. ⚙️ 서비스 설정 및 안내 (Android Card 5 1:1)
                settingsAndAccountCard

                // 6. 🔒 AES-256 금융급 데이터베이스 암호화 적용 중 (Android Card 6 1:1)
                aesSecurityCard

                // 7. 사업자 법적 고지 푸터 (웜 베이지 배경 위 투명 배치 — Android 1:1)
                transparentLegalFooter
            }
            .padding(.horizontal, 16)
            .padding(.top, 12)
            .padding(.bottom, 32)
        }
        .scrollDismissesKeyboard(.interactively)
        .background(BaldongTheme.background)
        .onAppear {
            isTabActive = (store.selectedTab == .myPage)
            syncProfileFields()
        }
        .onDisappear {
            isTabActive = false
            persistProfileDraftIfChanged(showFeedback: false)
        }
        .onChange(of: store.selectedTab) { newTab in
            let wasActive = isTabActive
            let nowActive = (newTab == .myPage)
            guard wasActive != nowActive else { return }
            isTabActive = nowActive
            if wasActive && !nowActive {
                DispatchQueue.main.async {
                    persistProfileDraftIfChanged(showFeedback: false)
                }
            } else if !wasActive && nowActive {
                syncProfileFields()
            }
        }
        .onChange(of: scenePhase) { newPhase in
            if newPhase != .active {
                persistProfileDraftIfChanged(showFeedback: false)
            }
        }
        .onChange(of: store.profile.userId) { _ in
            syncProfileFields()
        }
        .onChange(of: store.profile.ownerName) { newVal in
            if focusedField != .ownerName && ownerName != newVal { ownerName = newVal }
        }
        .onChange(of: store.profile.ownerPhone) { newVal in
            if focusedField != .ownerPhone && ownerPhone != newVal { ownerPhone = newVal }
        }
        .onChange(of: store.profile.pickupAddress) { newVal in
            if focusedField != .pickupAddress && pickupAddress != newVal { pickupAddress = newVal }
        }
        .onChange(of: store.profile.detailAddress) { newVal in
            if focusedField != .detailAddress && detailAddress != newVal { detailAddress = newVal }
        }
        .sheet(isPresented: $showAddressSearch) {
            KakaoAddressSearchSheet { zip, road in
                let cleanZip = zip.trimmingCharacters(in: .whitespacesAndNewlines)
                let cleanRoad = road.trimmingCharacters(in: .whitespacesAndNewlines)
                let formatted = cleanZip.isEmpty ? cleanRoad : "[\(cleanZip)] \(cleanRoad)"
                pickupAddress = formatted
                store.profile.ownerName = ownerName.trimmingCharacters(in: .whitespacesAndNewlines)
                store.profile.ownerPhone = ownerPhone.trimmingCharacters(in: .whitespacesAndNewlines)
                store.profile.pickupAddress = formatted
                store.profile.detailAddress = detailAddress.trimmingCharacters(in: .whitespacesAndNewlines)
                store.saveProfile(syncCloud: true, syncAddressFields: true)
                store.showToast("📮 우편번호·도로명 주소가 자동 저장되었습니다! 상세 주소 입력 후 저장해 주세요.")
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
                    focusedField = .detailAddress
                }
            }
        }
        .sheet(isPresented: $showPointHistory) {
            PointHistorySheet()
                .environmentObject(store)
        }
        .sheet(isPresented: $showCouponWallet) {
            CouponWalletSheet()
                .environmentObject(store)
        }
        .sheet(isPresented: $showEventRewards) {
            EventRewardsSheet()
                .environmentObject(store)
        }
        .sheet(isPresented: $showTermsInfo) {
            TermsInfoSheet()
        }
        .alert("로그아웃", isPresented: $showLogoutConfirm) {
            Button("취소", role: .cancel) {}
            Button("로그아웃", role: .destructive) {
                store.logout()
            }
        } message: {
            Text("발자국동행 계정에서 로그아웃하시겠습니까?")
        }
        .alert("회원 탈퇴", isPresented: $showDeleteConfirm) {
            Button("취소", role: .cancel) {}
            Button("영구 탈퇴", role: .destructive) {
                store.deleteAccountAndReset()
            }
        } message: {
            Text("보유 포인트(\(BaldongTheme.formatPoints(store.profile.points)))와 계정·예약·반려동물 데이터가 모두 영구 파기되며 복구할 수 없습니다.")
        }
    }

    private func syncProfileFields() {
        let rawName = store.profile.ownerName.trimmingCharacters(in: .whitespacesAndNewlines)
        ownerName = rawName == "홍길동" ? "" : rawName
        ownerPhone = store.profile.ownerPhone
        pickupAddress = store.profile.pickupAddress
        detailAddress = store.profile.detailAddress
        if ownerPhone.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            || pickupAddress.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            isEditingProfile = true
        }
    }

    private func persistProfileDraftIfChanged(showFeedback: Bool) {
        let rawCleanName = ownerName.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanName = rawCleanName == "홍길동" ? "" : rawCleanName
        let cleanPhone = ownerPhone.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanAddr = pickupAddress.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanDetail = detailAddress.trimmingCharacters(in: .whitespacesAndNewlines)

        let changed = cleanName != store.profile.ownerName
            || cleanPhone != store.profile.ownerPhone
            || cleanAddr != store.profile.pickupAddress
            || cleanDetail != store.profile.detailAddress

        if changed || showFeedback {
            ownerName = cleanName
            store.profile.ownerName = cleanName
            store.profile.ownerPhone = cleanPhone
            store.profile.pickupAddress = cleanAddr
            store.profile.detailAddress = cleanDetail
            store.saveProfile(syncCloud: true, syncAddressFields: true) { _ in
                if showFeedback {
                    isEditingProfile = false
                    store.showToast("💾 보호자 프로필 및 주소가 안전하게 저장되었습니다.")
                }
            }
        }
    }

    // MARK: - Card 1: 👤 내 프로필 요약 + 접기/펼치기 회원 정보 수정 (Android 1:1)
    private var profileAndAddressCard: some View {
        let fullAddrSummary = [
            pickupAddress.trimmingCharacters(in: .whitespacesAndNewlines),
            detailAddress.trimmingCharacters(in: .whitespacesAndNewlines)
        ].filter { !$0.isEmpty }.joined(separator: " ")

        return VStack(alignment: .leading, spacing: 11) {
            HStack(spacing: 10) {
                ZStack {
                    Circle()
                        .fill(Color(hex: 0xE0F2FE))
                        .frame(width: 44, height: 44)
                    Text("👤").font(.system(size: 20))
                }

                VStack(alignment: .leading, spacing: 2) {
                    Text(ownerName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "보호자님" : ownerName)
                        .font(.system(size: 16, weight: .heavy))
                        .foregroundColor(BaldongTheme.textPrimary)
                        .lineLimit(1)
                    Text(ownerPhone.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "연락처 미등록" : ownerPhone)
                        .font(.system(size: 12))
                        .foregroundColor(BaldongTheme.accentSlate)
                        .lineLimit(1)
                }

                Spacer(minLength: 4)

                Button {
                    withAnimation(.easeInOut(duration: 0.2)) {
                        isEditingProfile.toggle()
                    }
                } label: {
                    Text(isEditingProfile ? "접기 ▲" : "✏️ 정보 수정")
                        .font(.system(size: 11.5, weight: .bold))
                        .foregroundColor(BaldongTheme.accentSky)
                        .padding(.horizontal, 11)
                        .padding(.vertical, 6)
                        .background(Color.white)
                        .cornerRadius(20)
                        .overlay(RoundedRectangle(cornerRadius: 20).stroke(BaldongTheme.accentSky, lineWidth: 1))
                }
            }

            HStack(spacing: 6) {
                Text("📍").font(.system(size: 13))
                Text(fullAddrSummary.isEmpty ? "자택 주소를 등록하면 예약 시 자동 입력됩니다." : fullAddrSummary)
                    .font(.system(size: 12))
                    .foregroundColor(fullAddrSummary.isEmpty ? Color(hex: 0x94A3B8) : BaldongTheme.textBody)
                    .lineLimit(2)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 9)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(BaldongTheme.softCardBg)
            .cornerRadius(10)
            .overlay(RoundedRectangle(cornerRadius: 10).stroke(Color(hex: 0xE2E8F0), lineWidth: 1))

            if isEditingProfile {
                Divider()

                VStack(alignment: .leading, spacing: 4) {
                    Text("보호자 실명")
                        .font(.system(size: 11.5, weight: .bold))
                        .foregroundColor(BaldongTheme.textBody)
                    TextField("보호자 실명 입력", text: $ownerName)
                        .focused($focusedField, equals: .ownerName)
                        .font(.system(size: 14))
                        .padding(11)
                        .background(BaldongTheme.softCardBg)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))
                }

                VStack(alignment: .leading, spacing: 4) {
                    Text("보호자 휴대폰 번호")
                        .font(.system(size: 11.5, weight: .bold))
                        .foregroundColor(BaldongTheme.textBody)
                    TextField("010-0000-0000", text: $ownerPhone)
                        .focused($focusedField, equals: .ownerPhone)
                        .font(.system(size: 14))
                        .keyboardType(.phonePad)
                        .padding(11)
                        .background(BaldongTheme.softCardBg)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))
                }

                VStack(alignment: .leading, spacing: 6) {
                    HStack {
                        Text("📍 보호자 자택 주소 (도로명)")
                            .font(.system(size: 12, weight: .bold))
                            .foregroundColor(BaldongTheme.textBody)
                        Spacer()
                        Button {
                            showAddressSearch = true
                        } label: {
                            Text("🔍 우편번호 · 주소 검색")
                                .font(.system(size: 11, weight: .bold))
                                .padding(.horizontal, 10)
                                .padding(.vertical, 6)
                                .background(BaldongTheme.accentSky)
                                .foregroundColor(.white)
                                .cornerRadius(8)
                        }
                    }

                    TextField("도로명 주소를 검색하거나 직접 입력하세요", text: $pickupAddress)
                        .focused($focusedField, equals: .pickupAddress)
                        .font(.system(size: 13.5))
                        .padding(11)
                        .background(BaldongTheme.softCardBg)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))
                }

                VStack(alignment: .leading, spacing: 4) {
                    Text("🏢 자택 상세 주소 (동/호수)")
                        .font(.system(size: 11.5, weight: .bold))
                        .foregroundColor(BaldongTheme.textBody)
                    TextField("예: 101동 1203호", text: $detailAddress)
                        .focused($focusedField, equals: .detailAddress)
                        .font(.system(size: 13.5))
                        .padding(11)
                        .background(BaldongTheme.softCardBg)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))
                }

                HStack {
                    Spacer()
                    Button {
                        persistProfileDraftIfChanged(showFeedback: true)
                    } label: {
                        Text("프로필 정보 변경 저장")
                            .font(.system(size: 13, weight: .bold))
                            .padding(.horizontal, 16)
                            .padding(.vertical, 10)
                            .background(BaldongTheme.accentSky)
                            .foregroundColor(.white)
                            .cornerRadius(10)
                    }
                }
                .padding(.top, 2)
            }
        }
        .baldongCard(borderColor: BaldongTheme.warmBrown, cornerRadius: 16, padding: 16)
    }

    // MARK: - Card 2: 💳 안심 결제 수단 안내 (Android 1:1)
    private var paymentPolicyCard: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("💳 안심 결제 수단 안내")
                    .font(.system(size: 15, weight: .bold))
                    .foregroundColor(BaldongTheme.textPrimary)
                Spacer()
                Text("🔒 보안 준수")
                    .font(.system(size: 10.5, weight: .bold))
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .background(Color(hex: 0xDCFCE7))
                    .foregroundColor(BaldongTheme.accentGreenDark)
                    .cornerRadius(6)
            }

            Text("• 본 앱은 전자금융거래법 및 보안 규정을 준수하여 카드 번호·유효기간·CVC 등 민감 결제 정보를 기기 내에 보관하지 않습니다.")
                .font(.system(size: 11.5))
                .foregroundColor(BaldongTheme.textBody)
                .lineSpacing(3)

            Text("• 예약 시 네이버페이·카카오페이·토스페이·신용/체크카드 공식 보안 결제 모듈을 통해 사전 가승인으로 안전하게 처리됩니다.")
                .font(.system(size: 11.5))
                .foregroundColor(BaldongTheme.textBody)
                .lineSpacing(3)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .baldongCard(borderColor: Color(hex: 0xE2E8F0), cornerRadius: 16, padding: 16)
    }

    // MARK: - Card 3: 💰 내 포인트 · 보유 쿠폰 (Android 1:1)
    private var pointsWalletCard: some View {
        let usableCoupons = store.coupons.filter { !$0.isUsed }
        return VStack(alignment: .leading, spacing: 11) {
            HStack {
                Text("💰 내 포인트 · 보유 쿠폰")
                    .font(.system(size: 15.5, weight: .bold))
                    .foregroundColor(BaldongTheme.textPrimary)
                Spacer()
                Text("계정: \(store.accountDisplayLabel)")
                    .font(.system(size: 10, weight: .bold))
                    .foregroundColor(BaldongTheme.accentSky)
                    .lineLimit(1)
                    .padding(.horizontal, 7)
                    .padding(.vertical, 3)
                    .background(Color(hex: 0xE0F2FE))
                    .cornerRadius(6)
            }

            // 시그니처 골드 포인트 배너 (#FEF3C7 bg, #F59E0B border)
            HStack {
                VStack(alignment: .leading, spacing: 3) {
                    Text("현재 보유 포인트")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(BaldongTheme.accentAmberDark)
                    Text("1P = 1원 예약 시 즉시 차감")
                        .font(.system(size: 10.5))
                        .foregroundColor(Color(hex: 0xB45309))
                }
                Spacer()
                Text("\(BaldongTheme.formatNumber(store.profile.points)) P")
                    .font(.system(size: 22, weight: .heavy))
                    .foregroundColor(BaldongTheme.accentAmber)
            }
            .padding(14)
            .background(Color(hex: 0xFEF3C7))
            .cornerRadius(12)
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color(hex: 0xF59E0B), lineWidth: 1))

            // 🎟️ 보유 할인 쿠폰 요약 배너 (터치 시 쿠폰함 시트 — Android 1:1)
            Button {
                showCouponWallet = true
            } label: {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("🎟️ 보유 할인 쿠폰")
                            .font(.system(size: 12, weight: .bold))
                            .foregroundColor(Color(hex: 0x3730A3))
                        Text(usableCoupons.isEmpty ? "현재 사용 가능한 쿠폰이 없습니다" : "예약 시 터치 한 번으로 즉시 할인 적용")
                            .font(.system(size: 10.5))
                            .foregroundColor(Color(hex: 0x4F46E5))
                    }
                    Spacer()
                    Text("\(usableCoupons.count)장 보기 ➔")
                        .font(.system(size: 11.5, weight: .bold))
                        .foregroundColor(.white)
                        .padding(.horizontal, 9)
                        .padding(.vertical, 5)
                        .background(Color(hex: 0x4F46E5))
                        .cornerRadius(8)
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .background(Color(hex: 0xEEF2FF))
                .cornerRadius(12)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color(hex: 0xC7D2FE), lineWidth: 1))
            }
            .buttonStyle(.plain)

            // 1년 유효기간 자동 소멸 안내 박스 (#FFFBEB bg, #FDE68A border)
            VStack(alignment: .leading, spacing: 4) {
                Text("⚠️ 미사용 포인트 자동 소멸 안내 (유효기간 1년)")
                    .font(.system(size: 11, weight: .bold))
                    .foregroundColor(BaldongTheme.accentAmberDark)
                Text("• 적립된 포인트는 적립일로부터 1년(365일) 경과 시 자정에 자동 소멸됩니다.")
                    .font(.system(size: 10.5))
                    .foregroundColor(Color(hex: 0x78350F))
                Text("• 동행 예약 시 보유 포인트를 1P 단위로 즉시 차감 할인받으실 수 있습니다.")
                    .font(.system(size: 10.5))
                    .foregroundColor(Color(hex: 0x78350F))
            }
            .padding(10)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(BaldongTheme.softAmberBg)
            .cornerRadius(10)
            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softAmberBorder, lineWidth: 1))

            // 하단 2분할 버튼 (Android: Outlined sky + Solid amber #D97706)
            HStack(spacing: 8) {
                Button {
                    showPointHistory = true
                } label: {
                    Text("📋 적립/차감/소멸 내역")
                        .font(.system(size: 12, weight: .bold))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 11)
                        .background(Color.white)
                        .foregroundColor(BaldongTheme.accentSky)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.accentSky, lineWidth: 1))
                }

                Button {
                    showEventRewards = true
                } label: {
                    Text("🎁 이벤트 탭 열기")
                        .font(.system(size: 12, weight: .bold))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 11)
                        .background(BaldongTheme.accentAmber)
                        .foregroundColor(.white)
                        .cornerRadius(10)
                }
            }
        }
        .padding(16)
        .background(
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .fill(Color.white)
                .shadow(color: Color.black.opacity(0.04), radius: 4, x: 0, y: 2)
        )
        .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(BaldongTheme.accentAmber, lineWidth: 1.5))
    }

    // MARK: - Card 4: 🎧 발자국동행 고객센터 (Android 1:1)
    private var customerServiceCard: some View {
        VStack(alignment: .leading, spacing: 11) {
            Text("🎧 발자국동행 고객센터")
                .font(.system(size: 15.5, weight: .bold))
                .foregroundColor(BaldongTheme.textPrimary)

            VStack(alignment: .leading, spacing: 7) {
                HStack {
                    Text("📞 대표 전화번호")
                        .font(.system(size: 12.5, weight: .bold))
                        .foregroundColor(BaldongTheme.textBody)
                    Spacer()
                    Text(AuthSecurityHelper.officialSupportPhone)
                        .font(.system(size: 16, weight: .bold))
                        .foregroundColor(BaldongTheme.accentSky)
                }
                Divider()
                Text("• 운영시간: 연중무휴 09:00 ~ 19:00")
                    .font(.system(size: 11.5))
                    .foregroundColor(BaldongTheme.accentSlate)
                Text("• 🚨 긴급출동: 운영시간(09:00~19:00) 내 최우선 배차 (19시 이후 심야 출동 불가)")
                    .font(.system(size: 11, weight: .bold))
                    .foregroundColor(BaldongTheme.accentRed)
                    .lineSpacing(2)
            }
            .padding(12)
            .background(BaldongTheme.softCardBg)
            .cornerRadius(10)
            .overlay(RoundedRectangle(cornerRadius: 10).stroke(Color(hex: 0xE2E8F0), lineWidth: 1))

            HStack(spacing: 8) {
                Button {
                    PhoneDialHelper.dial(AuthSecurityHelper.officialSupportPhone)
                } label: {
                    Text("📞 고객센터 전화걸기")
                        .font(.system(size: 12, weight: .bold))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 11)
                        .background(BaldongTheme.accentSky)
                        .foregroundColor(.white)
                        .cornerRadius(10)
                }

                Button {
                    PhoneDialHelper.openMail(
                        to: "k7turbo@naver.com",
                        subject: "[발자국동행 대표 1:1 문의] \(store.profile.ownerName)",
                        body: "안녕하세요, 발자국동행 대표 1:1 문의드립니다.\n\n- 연락처: \(store.profile.ownerPhone)\n- 문의 내용:\n"
                    )
                } label: {
                    Text("✉️ 대표 1:1 문의")
                        .font(.system(size: 12, weight: .bold))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 11)
                        .background(Color.white)
                        .foregroundColor(BaldongTheme.accentSky)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.accentSky, lineWidth: 1))
                }
            }
        }
        .baldongCard(borderColor: BaldongTheme.warmBrown, cornerRadius: 16, padding: 16)
    }

    // MARK: - Card 5: ⚙️ 서비스 설정 및 안내 (Android 1:1)
    private var settingsAndAccountCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("⚙️ 서비스 설정 및 안내")
                .font(.system(size: 15.5, weight: .bold))
                .foregroundColor(BaldongTheme.textPrimary)

            Toggle(isOn: Binding(
                get: { store.profile.pushEnabled },
                set: { val in
                    if val {
                        UNUserNotificationCenter.current().getNotificationSettings { settings in
                            DispatchQueue.main.async {
                                switch settings.authorizationStatus {
                                case .authorized, .provisional, .ephemeral:
                                    store.profile.pushEnabled = true
                                    store.saveProfile(syncCloud: false)
                                case .notDetermined:
                                    UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .badge, .sound]) { granted, _ in
                                        DispatchQueue.main.async {
                                            store.profile.pushEnabled = granted
                                            store.saveProfile(syncCloud: false)
                                            if !granted {
                                                store.showToast("알림 권한이 거부되었습니다. 아이폰 설정에서 허용해 주세요.")
                                            }
                                        }
                                    }
                                case .denied:
                                    store.profile.pushEnabled = false
                                    store.saveProfile(syncCloud: false)
                                    store.showToast("아이폰 [설정 > 알림 > 발자국동행]에서 알림을 허용해 주세요.")
                                    if let url = URL(string: UIApplication.openSettingsURLString) {
                                        UIApplication.shared.open(url)
                                    }
                                @unknown default:
                                    store.profile.pushEnabled = true
                                    store.saveProfile(syncCloud: false)
                                }
                            }
                        }
                    } else {
                        store.profile.pushEnabled = false
                        store.saveProfile(syncCloud: false)
                    }
                }
            )) {
                Text("응급 출동 및 상태 알림 수신")
                    .font(.system(size: 13.5, weight: .medium))
                    .foregroundColor(BaldongTheme.textPrimary)
            }
            .tint(BaldongTheme.accentSky)

            Divider()

            Button {
                showEventRewards = true
            } label: {
                HStack {
                    Text("⭐ 앱 평가 및 리뷰 작성 (+3,000P)")
                        .font(.system(size: 13.5, weight: .bold))
                        .foregroundColor(BaldongTheme.accentAmber)
                    Spacer()
                    Text("➔")
                        .font(.system(size: 13, weight: .bold))
                        .foregroundColor(BaldongTheme.accentAmber)
                }
                .padding(.vertical, 5)
            }
            .buttonStyle(.plain)

            Divider()

            Button {
                showTermsInfo = true
            } label: {
                HStack {
                    Text("서비스 이용약관 및 개인정보 처리방침")
                        .font(.system(size: 13.5, weight: .medium))
                        .foregroundColor(BaldongTheme.accentSlate)
                    Spacer()
                    Text("➔")
                        .font(.system(size: 13))
                        .foregroundColor(BaldongTheme.accentSlate)
                }
                .padding(.vertical, 5)
            }
            .buttonStyle(.plain)

            Divider()

            Button {
                showLogoutConfirm = true
            } label: {
                HStack {
                    Text("🚪 로그아웃")
                        .font(.system(size: 13.5, weight: .medium))
                        .foregroundColor(BaldongTheme.accentSlate)
                    Spacer()
                    Text("➔")
                        .font(.system(size: 13))
                        .foregroundColor(BaldongTheme.accentSlate)
                }
                .padding(.vertical, 5)
            }
            .buttonStyle(.plain)

            Divider()

            Button {
                showDeleteConfirm = true
            } label: {
                HStack {
                    Text("회원 탈퇴 (계정 및 데이터 영구 파기)")
                        .font(.system(size: 13.5, weight: .bold))
                        .foregroundColor(Color(hex: 0xEF4444))
                    Spacer()
                    Text("➔")
                        .font(.system(size: 13, weight: .bold))
                        .foregroundColor(Color(hex: 0xEF4444))
                }
                .padding(.vertical, 5)
            }
            .buttonStyle(.plain)
        }
        .baldongCard(borderColor: BaldongTheme.warmBrown, cornerRadius: 16, padding: 16)
    }

    // MARK: - Card 6: 🔒 AES-256 금융급 데이터베이스 암호화 적용 중 (Android 1:1)
    private var aesSecurityCard: some View {
        HStack(alignment: .center, spacing: 12) {
            Text("🔒").font(.system(size: 26))
            VStack(alignment: .leading, spacing: 3) {
                Text("AES-256 금융급 데이터베이스 암호화 적용 중")
                    .font(.system(size: 12.5, weight: .bold))
                    .foregroundColor(BaldongTheme.accentGreenDark)
                Text("보호자 개인정보 및 자택 도어락 출입 정보는 시한부 암호화 처리되며 이송 완료 즉시 시스템에서 영구 파기됩니다.")
                    .font(.system(size: 11))
                    .foregroundColor(Color(hex: 0x166534))
                    .lineSpacing(2)
            }
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(BaldongTheme.softGreenBg)
        .cornerRadius(14)
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(BaldongTheme.softGreenBorder, lineWidth: 1))
    }

    // MARK: - 사업자 법적 고지 투명 푸터 (Android #EFE5D5 웜 베이지 배경 위 직접 배치 1:1)
    private var transparentLegalFooter: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text("(주)위드파우 | 대표자: 최지훈, 이선하")
                .font(.system(size: 11.5, weight: .bold))
                .foregroundColor(BaldongTheme.accentSlate)
            Text("사업자등록번호: 등록 준비 중 | 통신판매업신고: 준비 중")
            Text("고객센터: \(AuthSecurityHelper.officialSupportPhone) (연중무휴 09:00 ~ 19:00)")
            Text("이메일: k7turbo@naver.com | 서비스 지역: 부산광역시 · 양산시 전 지역")
            Text("개인정보보호책임자: 최지훈 | 클라우드 연동: \(store.cloudStatusText)")
            Text("Copyright © 2026 (주)위드파우 발자국동행. All rights reserved.")
                .padding(.top, 2)
        }
        .font(.system(size: 10.5))
        .foregroundColor(BaldongTheme.textSecondary)
        .padding(.horizontal, 6)
        .padding(.top, 6)
    }
}

// MARK: - 🎟️ 보유 쿠폰함 시트 (Android 1:1)
struct CouponWalletSheet: View {
    @EnvironmentObject var store: BaldongAppStore
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let usableCount = store.coupons.filter { !$0.isUsed }.count
        NavigationStack {
            ScrollView {
                LazyVStack(spacing: 10) {
                    if store.coupons.isEmpty {
                        Text("현재 보유 중인 쿠폰이 없습니다.")
                            .font(.subheadline)
                            .foregroundColor(.gray)
                            .padding(.top, 40)
                    } else {
                        ForEach(store.coupons) { coupon in
                            VStack(alignment: .leading, spacing: 5) {
                                HStack {
                                    Text("\(BaldongTheme.formatWon(coupon.discountAmount)) 할인")
                                        .font(.system(size: 16, weight: .heavy))
                                        .foregroundColor(coupon.isUsed ? Color(hex: 0x94A3B8) : Color(hex: 0x4338CA))
                                    Spacer()
                                    Text(coupon.isUsed ? "사용 완료" : "사용 가능")
                                        .font(.system(size: 10.5, weight: .bold))
                                        .foregroundColor(coupon.isUsed ? BaldongTheme.textSecondary : BaldongTheme.accentGreenDark)
                                        .padding(.horizontal, 8)
                                        .padding(.vertical, 3)
                                        .background(coupon.isUsed ? Color(hex: 0xE2E8F0) : Color(hex: 0xDCFCE7))
                                        .cornerRadius(6)
                                }
                                Text(coupon.title)
                                    .font(.system(size: 13, weight: .bold))
                                    .foregroundColor(BaldongTheme.textPrimary)
                                if !coupon.validUntil.isEmpty {
                                    Text("유효기간: ~\(coupon.validUntil) · 최소 주문 \(BaldongTheme.formatWon(coupon.minOrderAmount))")
                                        .font(.system(size: 11))
                                        .foregroundColor(BaldongTheme.textSecondary)
                                }
                            }
                            .padding(14)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(coupon.isUsed ? BaldongTheme.softSlateBg : Color(hex: 0xEEF2FF))
                            .cornerRadius(12)
                            .overlay(
                                RoundedRectangle(cornerRadius: 12)
                                    .stroke(coupon.isUsed ? BaldongTheme.softSlateBorder : Color(hex: 0xA5B4FC), lineWidth: 1)
                            )
                        }
                    }
                }
                .padding(16)
            }
            .background(BaldongTheme.background)
            .navigationTitle("🎟️ 내 보유 쿠폰 (\(usableCount)장)")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
        }
    }
}

// MARK: - 포인트 내역 시트
struct PointHistorySheet: View {
    @EnvironmentObject var store: BaldongAppStore
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                LazyVStack(spacing: 12) {
                    HStack {
                        VStack(alignment: .leading, spacing: 4) {
                            Text("현재 사용 가능 포인트")
                                .font(.caption.bold())
                                .foregroundColor(.white.opacity(0.9))
                            Text(BaldongTheme.formatPoints(store.profile.points))
                                .font(.title.bold())
                                .foregroundColor(.white)
                        }
                        Spacer()
                        Text("💰")
                            .font(.largeTitle)
                    }
                    .padding(16)
                    .background(BaldongTheme.accentAmber)
                    .cornerRadius(16)

                    ForEach(store.pointLogs) { log in
                        HStack {
                            VStack(alignment: .leading, spacing: 3) {
                                Text(log.title)
                                    .font(.subheadline.bold())
                                    .foregroundColor(BaldongTheme.textPrimary)
                                Text("\(log.dateText) · \(log.expireDateText)")
                                    .font(.caption2)
                                    .foregroundColor(BaldongTheme.textSecondary)
                            }
                            Spacer()
                            Text("\(log.isEarned ? "+" : "-")\(BaldongTheme.formatPoints(log.amount))")
                                .font(.subheadline.bold())
                                .foregroundColor(log.isEarned ? BaldongTheme.accentGreen : BaldongTheme.accentRed)
                        }
                        .baldongCard()
                    }
                }
                .padding(14)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("💰 포인트 적립·사용 내역")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
        }
    }
}

// MARK: - 출석 룰렛 & 추천인 리워드 이벤트 시트 (Android EventScreen 100% 동일)
struct EventRewardsSheet: View {
    @EnvironmentObject var store: BaldongAppStore
    @Environment(\.dismiss) private var dismiss

    @State private var isSpinning: Bool = false
    @State private var resultBanner: String? = nil
    @State private var friendCodeInput: String = ""
    @State private var blogPostUrlInput: String = ""
    @State private var isSubmittingBlogEvent: Bool = false
    @State private var blogSubmitDoneMessage: String? = nil

    private var todayKey: String {
        BaldongDateFormatters.dashYMD()
    }

    private var alreadySpunToday: Bool {
        store.profile.lastRouletteDate == todayKey
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 14) {
                    // 1. 매일 출석체크 럭키 룰렛
                    VStack(spacing: 12) {
                        Text("🎯 매일 100% 당첨 출석 룰렛")
                            .font(.headline)
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text("하루 1회 참여 가능! 최소 100P ~ 최대 2,000P 즉시 적립")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)

                        ZStack {
                            Circle()
                                .fill(BaldongTheme.softAmberBg)
                                .frame(width: 112, height: 112)
                                .overlay(Circle().stroke(BaldongTheme.accentOrange, lineWidth: 3))
                            Text(isSpinning ? "🌀" : "🎁")
                                .font(.system(size: 46))
                        }

                        if let banner = resultBanner {
                            Text(banner)
                                .font(.subheadline.bold())
                                .foregroundColor(BaldongTheme.accentGreenDark)
                                .padding(10)
                                .frame(maxWidth: .infinity)
                                .background(BaldongTheme.softGreenBg)
                                .cornerRadius(10)
                        }

                        Button {
                            guard !alreadySpunToday && !isSpinning else { return }
                            // 회전 애니메이션(0.9초) 중 시트 닫기/재오픈 중복 적립 원천 차단
                            isSpinning = true
                            store.profile.lastRouletteDate = todayKey
                            store.saveProfile(syncCloud: false)
                            let prizes = [100, 200, 300, 500, 1000, 2000]
                            let win = prizes.randomElement() ?? 300
                            DispatchQueue.main.asyncAfter(deadline: .now() + 0.9) {
                                isSpinning = false
                                store.recordRouletteWin(amount: win, todayKey: todayKey)
                                resultBanner = "🎉 축하합니다! \(BaldongTheme.formatPoints(win))가 즉시 적립되었습니다!"
                            }
                        } label: {
                            Text(alreadySpunToday ? "✅ 오늘 출석 룰렛 참여 완료" : (isSpinning ? "룰렛 회전 중..." : "🎯 지금 룰렛 돌리기"))
                                .font(.headline)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 13)
                                .background(alreadySpunToday ? Color.gray : BaldongTheme.accentOrange)
                                .foregroundColor(.white)
                                .cornerRadius(12)
                        }
                        .disabled(alreadySpunToday || isSpinning)
                    }
                    .baldongCard(borderColor: BaldongTheme.accentOrange)

                    // 2. 친구 초대 추천인 코드
                    VStack(alignment: .leading, spacing: 10) {
                        Text("🤝 친구 초대하고 2,000P 받기")
                            .font(.headline)
                            .foregroundColor(BaldongTheme.textPrimary)

                        HStack {
                            Text("내 초대 코드: \(store.profile.referralCode)")
                                .font(.subheadline.bold().monospaced())
                                .foregroundColor(BaldongTheme.accentSkyDark)
                            Spacer()
                            Button {
                                UIPasteboard.general.string = store.profile.referralCode
                                store.showToast("초대 코드가 복사되었습니다!")
                            } label: {
                                Text("복사")
                                    .font(.caption.bold())
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 6)
                                    .background(BaldongTheme.accentSky)
                                    .foregroundColor(.white)
                                    .cornerRadius(8)
                            }
                        }
                        .padding(10)
                        .background(BaldongTheme.softSkyBg)
                        .cornerRadius(10)

                        if !store.profile.referralRedeemed {
                            HStack(spacing: 8) {
                                TextField("친구 초대 코드 6자리 입력", text: $friendCodeInput)
                                    .textInputAutocapitalization(.characters)
                                    .textFieldStyle(.roundedBorder)
                                Button {
                                    let code = friendCodeInput.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
                                    let myCode = store.profile.referralCode.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
                                    let isValidFormat = code.range(of: #"^[A-Z0-9]{6}$"#, options: .regularExpression) != nil
                                    guard isValidFormat, code != myCode else {
                                        store.showToast("본인 코드가 아닌 6자리 영문/숫자 친구 초대 코드를 입력해 주세요.")
                                        return
                                    }
                                    store.profile.referralRedeemed = true
                                    store.updatePoints(
                                        newPoints: store.profile.points + 2000,
                                        logTitle: "🤝 친구 초대 코드(\(code)) 적립",
                                        delta: 2000,
                                        isEarned: true
                                    )
                                    store.showToast("🎉 친구 초대 보상 2,000P 적립 완료!")
                                } label: {
                                    Text("등록")
                                        .font(.caption.bold())
                                        .padding(.horizontal, 14)
                                        .padding(.vertical, 9)
                                        .background(BaldongTheme.accentTeal)
                                        .foregroundColor(.white)
                                        .cornerRadius(8)
                                }
                            }
                        } else {
                            Text("✅ 친구 초대 코드 보상을 이미 수령하셨습니다.")
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.accentGreenDark)
                        }
                    }
                    .baldongCard()

                    // 3. 스토어 리뷰 응원 보너스 (+3,000P Android 동일)
                    VStack(alignment: .leading, spacing: 8) {
                        Text("⭐ 앱 평가 및 리뷰 작성 (+3,000P)")
                            .font(.headline)
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text("발자국동행 응원 후기를 남겨주시면 감사 포인트 3,000P를 즉시 적립해 드립니다.")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)

                        Button {
                            guard !store.profile.storeReviewClaimed else { return }
                            store.profile.storeReviewClaimed = true
                            store.updatePoints(
                                newPoints: store.profile.points + 3000,
                                logTitle: "⭐ 발자국동행 앱 평가 및 리뷰 감사 포인트",
                                delta: 3000,
                                isEarned: true
                            )
                            store.showToast("⭐ 감사 포인트 3,000P가 적립되었습니다!")
                        } label: {
                            Text(store.profile.storeReviewClaimed ? "✅ 리뷰 보너스 수령 완료" : "🎁 3,000P 리뷰 보너스 받기")
                                .font(.subheadline.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                                .background(store.profile.storeReviewClaimed ? Color.gray : BaldongTheme.accentSky)
                                .foregroundColor(.white)
                                .cornerRadius(10)
                        }
                        .disabled(store.profile.storeReviewClaimed)
                    }
                    .baldongCard()

                    // 4. 네이버 블로그 / 유튜브 포스팅 인증 (+10,000P · 관리자 포털 event_submissions 실시간 연동)
                    VStack(alignment: .leading, spacing: 10) {
                        Text("📝 블로그 / 유튜브 포스팅 인증 (+10,000P)")
                            .font(.headline)
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text("발자국동행 이용 후기를 블로그 또는 유튜브에 올려주신 뒤 URL을 제출해 주시면, 관리자 확인 후 10,000P를 즉시 지급해 드립니다.")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)

                        TextField("https://blog.naver.com/... 또는 유튜브 링크", text: $blogPostUrlInput)
                            .keyboardType(.URL)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled(true)
                            .textFieldStyle(.roundedBorder)

                        if let doneMsg = blogSubmitDoneMessage {
                            Text(doneMsg)
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.accentGreenDark)
                                .padding(9)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .background(BaldongTheme.softGreenBg)
                                .cornerRadius(8)
                        }

                        Button {
                            let url = blogPostUrlInput.trimmingCharacters(in: .whitespacesAndNewlines)
                            guard url.lowercased().hasPrefix("http://") || url.lowercased().hasPrefix("https://") || url.contains(".") else {
                                store.showToast("올바른 블로그 또는 유튜브 게시물 링크(URL)를 입력해 주세요.")
                                return
                            }
                            isSubmittingBlogEvent = true
                            store.submitBlogYoutubeEvent(postUrl: url) { ok in
                                isSubmittingBlogEvent = false
                                if ok {
                                    blogPostUrlInput = ""
                                    blogSubmitDoneMessage = "✅ 검수 신청이 관리자 포털에 정상 접수되었습니다! 확인 후 10,000P가 자동 지급됩니다."
                                    store.showToast("📝 10,000P 포스팅 검수 신청 완료!")
                                } else {
                                    store.showToast("⚠️ 네트워크 상태를 확인한 뒤 다시 신청해 주세요.")
                                }
                            }
                        } label: {
                            Text(isSubmittingBlogEvent ? "전송 중..." : "📨 10,000P 포스팅 검수 신청하기")
                                .font(.subheadline.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                                .background(isSubmittingBlogEvent ? Color.gray : BaldongTheme.accentTeal)
                                .foregroundColor(.white)
                                .cornerRadius(10)
                        }
                        .disabled(isSubmittingBlogEvent)
                    }
                    .baldongCard(borderColor: BaldongTheme.accentTeal.opacity(0.45))
                }
                .padding(14)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("🎁 출석 룰렛 · 이벤트")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
        }
    }
}

// MARK: - 약관 및 정책 안내 시트
private struct TermsInfoSheet: View {
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    policyBox(
                        title: "1. 서비스 이용약관",
                        body: "(주)위드파우 발자국동행은 반려동물 병원 동행, 접수·수납 대행 및 안전 귀가 케어 서비스를 제공합니다. 가드 배차 확정 전까지는 수수료 없이 무료 취소가 가능합니다."
                    )
                    policyBox(
                        title: "2. 개인정보처리방침",
                        body: "수집 항목: 보호자 성명, 연락처, 픽업 주소, 반려동물 건강 정보.\n수집된 개인정보는 병원 동행 배차 및 안전 케어 리포트 제공 목적 외에는 사용하지 않으며, 탈퇴 시 즉시 파기합니다."
                    )
                    policyBox(
                        title: "3. 위치기반서비스 이용약관",
                        body: "실시간 픽업 위치 안내 및 가드 차량 위치 공유를 위해 위치 정보를 활용하며, 보호자가 공유한 가족 추적 링크는 동행 완료 시 자동 종료됩니다."
                    )
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("📜 약관 및 정책")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
        }
    }

    private func policyBox(title: String, body: String) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title)
                .font(.subheadline.bold())
                .foregroundColor(BaldongTheme.textPrimary)
            Text(body)
                .font(.caption)
                .foregroundColor(BaldongTheme.textBody)
                .lineSpacing(4)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .baldongCard()
    }
}
