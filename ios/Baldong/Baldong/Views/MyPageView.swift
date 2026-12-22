import SwiftUI
import UIKit

// MARK: - 탭 3: 마이페이지 (Android MyPageScreen 100% 동일)
struct MyPageView: View {
    @EnvironmentObject var store: BaldongAppStore

    @State private var ownerName: String = ""
    @State private var ownerPhone: String = ""
    @State private var pickupAddress: String = ""
    @State private var detailAddress: String = ""

    @State private var showAddressSearch: Bool = false
    @State private var showPointHistory: Bool = false
    @State private var showEventRewards: Bool = false
    @State private var showTermsInfo: Bool = false
    @State private var showLogoutConfirm: Bool = false
    @State private var showDeleteConfirm: Bool = false

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                // 1. 👤 프로필 및 회원 정보 설정 (Android MyPageScreen 1:1 순서)
                profileAndAddressCard

                // 2. 💳 안심 결제 수단 및 가결제 안내 (🔒 보안 준수)
                paymentPolicyCard

                // 3. 💰 내 계정 적립 포인트 & 출석 룰렛 · 이벤트 카드
                pointsWalletCard

                // 4. 고객센터 & 실시간 문의
                customerServiceCard

                // 5. 서비스 설정 / 약관 / Firebase 연동 / 계정 관리
                settingsAndAccountCard

                // 6. AES-256 보안 안내 & 사업자 푸터
                securityAndFooterCard
            }
            .padding(.horizontal, 14)
            .padding(.top, 10)
            .padding(.bottom, 28)
        }
        .background(BaldongTheme.background)
        .onAppear {
            ownerName = store.profile.ownerName
            ownerPhone = store.profile.ownerPhone
            pickupAddress = store.profile.pickupAddress
            detailAddress = store.profile.detailAddress
        }
        .sheet(isPresented: $showAddressSearch) {
            KakaoAddressSearchSheet { _, road in
                pickupAddress = road
            }
        }
        .sheet(isPresented: $showPointHistory) {
            PointHistorySheet()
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
            Text("로그아웃하고 로그인 화면으로 이동하시겠습니까?")
        }
        .alert("회원 탈퇴", isPresented: $showDeleteConfirm) {
            Button("취소", role: .cancel) {}
            Button("탈퇴하기", role: .destructive) {
                store.deleteAccountAndReset()
            }
        } message: {
            Text("보유 포인트(\(BaldongTheme.formatPoints(store.profile.points)))와 계정 정보가 모두 삭제되며 복구할 수 없습니다.")
        }
    }

    // MARK: - 1. 보호자 프로필 & 주소 카드
    private var profileAndAddressCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 12) {
                BaldongLogoView(size: 46)
                VStack(alignment: .leading, spacing: 2) {
                    Text(store.profile.ownerName.isEmpty ? "발자국 보호자님" : "\(store.profile.ownerName) 보호자님")
                        .font(.headline)
                        .foregroundColor(BaldongTheme.textPrimary)
                    Text(store.accountDisplayLabel)
                        .font(.caption)
                        .foregroundColor(BaldongTheme.textSecondary)
                }
                Spacer()
                Text(store.profile.provider)
                    .font(.caption2.bold())
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .background(BaldongTheme.softSkyBg)
                    .foregroundColor(BaldongTheme.accentSkyDark)
                    .cornerRadius(8)
            }

            Divider()

            VStack(alignment: .leading, spacing: 8) {
                Text("보호자 성함")
                    .font(.caption.bold())
                    .foregroundColor(BaldongTheme.textSecondary)
                TextField("성함 입력", text: $ownerName)
                    .padding(10)
                    .background(BaldongTheme.softCardBg)
                    .cornerRadius(10)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.border, lineWidth: 1))

                Text("연락처")
                    .font(.caption.bold())
                    .foregroundColor(BaldongTheme.textSecondary)
                TextField("010-0000-0000", text: $ownerPhone)
                    .keyboardType(.phonePad)
                    .padding(10)
                    .background(BaldongTheme.softCardBg)
                    .cornerRadius(10)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.border, lineWidth: 1))

                HStack {
                    Text("기본 픽업 도로명 주소")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.textSecondary)
                    Spacer()
                    Button {
                        showAddressSearch = true
                    } label: {
                        Text("🔍 우편번호 · 주소 검색")
                            .font(.caption.bold())
                            .padding(.horizontal, 9)
                            .padding(.vertical, 4)
                            .background(BaldongTheme.accentSky)
                            .foregroundColor(.white)
                            .cornerRadius(7)
                    }
                }

                TextField("부산광역시 ... (검색 또는 직접 입력)", text: $pickupAddress)
                    .padding(10)
                    .background(BaldongTheme.softCardBg)
                    .cornerRadius(10)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.border, lineWidth: 1))

                TextField("상세 주소 (동/호수/공동현관 안내)", text: $detailAddress)
                    .padding(10)
                    .background(BaldongTheme.softCardBg)
                    .cornerRadius(10)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.border, lineWidth: 1))

                Button {
                    store.profile.ownerName = ownerName.trimmingCharacters(in: .whitespacesAndNewlines)
                    store.profile.ownerPhone = ownerPhone.trimmingCharacters(in: .whitespacesAndNewlines)
                    store.profile.pickupAddress = pickupAddress.trimmingCharacters(in: .whitespacesAndNewlines)
                    store.profile.detailAddress = detailAddress.trimmingCharacters(in: .whitespacesAndNewlines)
                    store.saveProfile(syncCloud: true)
                    store.showToast("💾 보호자 정보와 픽업 주소가 저장되었습니다.")
                } label: {
                    Text("💾 내 정보 저장하기")
                        .font(.subheadline.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                        .background(BaldongTheme.accentSky)
                        .foregroundColor(.white)
                        .cornerRadius(12)
                }
            }
        }
        .baldongCard()
    }

    // MARK: - 2. 포인트 지갑 & 이벤트 룰렛 카드
    private var pointsWalletCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                VStack(alignment: .leading, spacing: 3) {
                    Text("💰 보유 발자국 포인트")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.accentAmberDark)
                    Text(BaldongTheme.formatPoints(store.profile.points))
                        .font(.title2.bold())
                        .foregroundColor(BaldongTheme.textPrimary)
                }
                Spacer()
                Text("1P = 1원 즉시 할인")
                    .font(.caption2.bold())
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .background(BaldongTheme.softAmberBg)
                    .foregroundColor(BaldongTheme.accentAmberDark)
                    .cornerRadius(8)
            }

            HStack(spacing: 8) {
                Button {
                    showPointHistory = true
                } label: {
                    Text("📋 적립·사용 내역")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(BaldongTheme.softSlateBg)
                        .foregroundColor(BaldongTheme.textPrimary)
                        .cornerRadius(10)
                }

                Button {
                    showEventRewards = true
                } label: {
                    Text("🎯 출석 룰렛 · 이벤트")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(BaldongTheme.accentOrange)
                        .foregroundColor(.white)
                        .cornerRadius(10)
                }
            }
        }
        .baldongCard(borderColor: BaldongTheme.accentAmber)
    }

    // MARK: - 2. 안심 결제 수단 / 환불 정책 안내
    private var paymentPolicyCard: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack {
                Text("💳 안심 결제 수단 안내")
                    .font(.subheadline.bold())
                    .foregroundColor(BaldongTheme.textPrimary)
                Spacer()
                Text("🔒 보안 준수")
                    .font(.caption2.bold())
                    .padding(.horizontal, 7)
                    .padding(.vertical, 3)
                    .background(BaldongTheme.softGreenBg)
                    .foregroundColor(BaldongTheme.accentGreenDark)
                    .cornerRadius(6)
            }
            Text("• 예약 접수 시에는 예상 금액 기준 가승인(가결제)으로 진행되며, 가드 배차 확정 전까지는 언제든 100% 무료 취소 및 포인트 전액 환원이 가능합니다.\n• 병원 진료비는 병원 영수증 실비 그대로 보호자님 직접 수납(계좌이체/결제링크) 원칙으로 투명하게 정산됩니다.")
                .font(.caption)
                .foregroundColor(BaldongTheme.textBody)
                .lineSpacing(3)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .baldongCard()
    }

    // MARK: - 4. 고객센터
    private var customerServiceCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("📞 고객센터 & 안심 관제실")
                .font(.subheadline.bold())
                .foregroundColor(BaldongTheme.textPrimary)
            Text("운영시간: \(AuthSecurityHelper.officialSupportHours)\n긴급 배차·이용 문의·제휴 상담 모두 빠르게 도와드립니다.")
                .font(.caption)
                .foregroundColor(BaldongTheme.textSecondary)

            HStack(spacing: 8) {
                Button {
                    PhoneDialHelper.dial(AuthSecurityHelper.officialSupportPhone)
                } label: {
                    Text("📞 전화 상담")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(BaldongTheme.accentGreen)
                        .foregroundColor(.white)
                        .cornerRadius(10)
                }

                Button {
                    PhoneDialHelper.openMail(
                        to: "k7turbo@naver.com",
                        subject: "[발자국동행 iOS 문의] \(store.profile.ownerName)",
                        body: "안녕하세요, 발자국동행 이용 문의드립니다.\n\n- 연락처: \(store.profile.ownerPhone)\n- 문의 내용:\n"
                    )
                } label: {
                    Text("✉️ 이메일 문의")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(BaldongTheme.softSkyBg)
                        .foregroundColor(BaldongTheme.accentSkyDark)
                        .cornerRadius(10)
                }
            }
        }
        .baldongCard()
    }

    // MARK: - 5. 서비스 설정 & 계정 관리
    private var settingsAndAccountCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("⚙️ 앱 설정 및 계정 관리")
                .font(.subheadline.bold())
                .foregroundColor(BaldongTheme.textPrimary)

            Toggle(isOn: Binding(
                get: { store.profile.pushEnabled },
                set: { val in
                    store.profile.pushEnabled = val
                    store.saveProfile(syncCloud: false)
                }
            )) {
                Text("🔔 실시간 배차·진료 알림 수신")
                    .font(.subheadline)
                    .foregroundColor(BaldongTheme.textPrimary)
            }
            .tint(BaldongTheme.accentSky)

            Toggle(isOn: Binding(
                get: { store.isLargeFontMode },
                set: { store.toggleLargeFontMode($0) }
            )) {
                Text("🔤 큰 글씨 모드 (효도/시니어 최적화)")
                    .font(.subheadline)
                    .foregroundColor(BaldongTheme.textPrimary)
            }
            .tint(BaldongTheme.accentTeal)

            Divider()

            // Firebase 클라우드 연동 상태
            HStack(spacing: 8) {
                Circle()
                    .fill(store.isCloudConnected ? BaldongTheme.accentGreen : BaldongTheme.accentOrange)
                    .frame(width: 9, height: 9)
                Text(store.cloudStatusText)
                    .font(.caption)
                    .foregroundColor(BaldongTheme.textSecondary)
                Spacer()
            }

            Button {
                showTermsInfo = true
            } label: {
                HStack {
                    Text("📜 이용약관 · 개인정보처리방침 · 위치정보약관")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.textPrimary)
                    Spacer()
                    Image(systemName: "chevron.right")
                        .font(.caption)
                        .foregroundColor(BaldongTheme.textSecondary)
                }
                .padding(.vertical, 6)
            }

            HStack(spacing: 8) {
                Button {
                    showLogoutConfirm = true
                } label: {
                    Text("🚪 로그아웃")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(BaldongTheme.softSlateBg)
                        .foregroundColor(BaldongTheme.textPrimary)
                        .cornerRadius(10)
                }

                Button {
                    showDeleteConfirm = true
                } label: {
                    Text("회원 탈퇴")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(BaldongTheme.softRedBg)
                        .foregroundColor(BaldongTheme.accentRed)
                        .cornerRadius(10)
                }
            }
        }
        .baldongCard()
    }

    // MARK: - 6. AES-256 보안 카드 & 사업자 푸터
    private var securityAndFooterCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 8) {
                Image(systemName: "lock.shield.fill")
                    .foregroundColor(BaldongTheme.accentTeal)
                Text("AES-256 & Salted SHA-256 개인정보 안심 보호")
                    .font(.caption.bold())
                    .foregroundColor(BaldongTheme.accentTealDark)
            }
            .padding(10)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(BaldongTheme.softGreenBg)
            .cornerRadius(10)

            VStack(alignment: .leading, spacing: 3) {
                Text("(주)위드파우 · 발자국동행")
                    .font(.caption.bold())
                    .foregroundColor(BaldongTheme.textPrimary)
                Text("대표자: 최지훈, 이선하 | 고객센터: \(AuthSecurityHelper.officialSupportPhone)")
                Text("이메일: k7turbo@naver.com | 서비스 지역: 부산광역시 · 양산시 전 지역")
                Text("앱 버전: iOS 1.0 (Android v1.0.287 완전 동기화 에디션)")
            }
            .font(.system(size: 11))
            .foregroundColor(BaldongTheme.textSecondary)
        }
        .baldongCard()
    }
}

// MARK: - 포인트 내역 시트
struct PointHistorySheet: View {
    @EnvironmentObject var store: BaldongAppStore
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 12) {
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

    private var todayKey: String {
        let f = DateFormatter()
        f.dateFormat = "yyyy-MM-dd"
        return f.string(from: Date())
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
                            isSpinning = true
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
                                    guard code.count >= 4, code != store.profile.referralCode else {
                                        store.showToast("올바른 친구 초대 코드를 입력해 주세요.")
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

                    // 3. 스토어 리뷰 응원 보너스
                    VStack(alignment: .leading, spacing: 8) {
                        Text("⭐ 앱 리뷰 응원 1,000P 보너스")
                            .font(.headline)
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text("발자국동행 응원 후기를 남겨주시면 감사 포인트 1,000P를 드립니다.")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)

                        Button {
                            guard !store.profile.storeReviewClaimed else { return }
                            store.profile.storeReviewClaimed = true
                            store.updatePoints(
                                newPoints: store.profile.points + 1000,
                                logTitle: "⭐ 발자국동행 응원 리뷰 감사 포인트",
                                delta: 1000,
                                isEarned: true
                            )
                            store.showToast("⭐ 감사 포인트 1,000P가 적립되었습니다!")
                        } label: {
                            Text(store.profile.storeReviewClaimed ? "✅ 리뷰 보너스 수령 완료" : "🎁 1,000P 응원 보너스 받기")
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
