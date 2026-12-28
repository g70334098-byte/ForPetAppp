import SwiftUI
import AuthenticationServices
import CryptoKit
import UIKit

// MARK: - Apple Sign-In Nonce & 프로필 캐시 헬퍼 (iOS 16+ / App Store 4.8 준수)
private enum AppleSignInHelper {
    static func randomNonceString(length: Int = 32) -> String {
        let charset: [Character] = Array("0123456789ABCDEFGHIJKLMNOPQRSTUVXYZabcdefghijklmnopqrstuvwxyz-._")
        var result = ""
        result.reserveCapacity(length)
        for _ in 0..<length {
            if let ch = charset.randomElement() {
                result.append(ch)
            }
        }
        return result
    }

    static func sha256(_ input: String) -> String {
        let inputData = Data(input.utf8)
        let hashed = SHA256.hash(data: inputData)
        return hashed.compactMap { String(format: "%02x", $0) }.joined()
    }

    static func cacheAppleProfile(userId: String, email: String, name: String) {
        if !email.isEmpty {
            UserDefaults.standard.set(email, forKey: "baldong_apple_email_\(userId)")
        }
        if !name.isEmpty {
            UserDefaults.standard.set(name, forKey: "baldong_apple_name_\(userId)")
        }
    }

    static func cachedEmail(userId: String) -> String {
        UserDefaults.standard.string(forKey: "baldong_apple_email_\(userId)") ?? ""
    }

    static func cachedName(userId: String) -> String {
        UserDefaults.standard.string(forKey: "baldong_apple_name_\(userId)") ?? ""
    }
}

// MARK: - 1. 온보딩 4페이지 (Android OnboardingScreen.kt 100% 동일)
struct OnboardingView: View {
    @EnvironmentObject private var store: BaldongAppStore
    @State private var currentPage: Int = 0

    private let pages: [(String, String)] = [
        ("🚗 1:1 안심 픽업", "반려동물 전용 특화 차량으로\n보호자 없이도 안전하게 픽업합니다."),
        ("🏥 동물병원 안심 동행", "전문 지식을 갖춘 펫 가드가\n동물병원 진료를 밀착 동행합니다."),
        ("📄 상세 진료 리포트", "진료 소견과 영수증, 처방전을\n스마트폰으로 즉시 전송해 드립니다."),
        ("📸 귀가 안심 인증", "진료 후 아이를 집안에 인계하고\n안전 귀가 인증샷을 보내드립니다.")
    ]

    var body: some View {
        VStack(spacing: 0) {
            Spacer()

            TabView(selection: $currentPage) {
                ForEach(0..<pages.count, id: \.self) { index in
                    VStack(spacing: 24) {
                        Text(pages[index].0)
                            .font(.system(size: 24, weight: .bold))
                            .foregroundColor(BaldongTheme.accentAmberDark)
                            .multilineTextAlignment(.center)

                        Text(pages[index].1)
                            .font(.system(size: 16))
                            .foregroundColor(Color(hex: 0x78350F))
                            .multilineTextAlignment(.center)
                            .lineSpacing(6)
                    }
                    .padding(.horizontal, 24)
                    .tag(index)
                }
            }
            .tabViewStyle(.page(indexDisplayMode: .never))
            .frame(height: 220)

            Spacer()

            HStack(spacing: 8) {
                ForEach(0..<pages.count, id: \.self) { idx in
                    Circle()
                        .fill(currentPage == idx ? BaldongTheme.accentAmberDark : Color(hex: 0xD4D4D8))
                        .frame(width: currentPage == idx ? 10 : 8, height: currentPage == idx ? 10 : 8)
                }
            }
            .padding(.bottom, 28)

            Button(action: {
                if currentPage < pages.count - 1 {
                    withAnimation { currentPage += 1 }
                } else {
                    store.completeOnboarding()
                }
            }) {
                Text(currentPage < pages.count - 1 ? "다음" : "시작하기")
                    .font(.system(size: 16, weight: .bold))
                    .foregroundColor(.white)
                    .frame(maxWidth: .infinity)
                    .frame(height: 54)
                    .background(BaldongTheme.accentAmber)
                    .cornerRadius(12)
            }
            .padding(.horizontal, 24)
            .padding(.bottom, 32)
        }
        .background(BaldongTheme.background.ignoresSafeArea())
    }
}

// MARK: - 2. 약관 동의 화면 (Android TermsAgreementScreen.kt 100% 동일)
struct TermsAgreementView: View {
    @EnvironmentObject private var store: BaldongAppStore
    @State private var term1: Bool = false
    @State private var term2: Bool = false
    @State private var term3: Bool = false

    private var allAgreed: Bool { term1 && term2 && term3 }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text("발자국동행 서비스 이용을 위해\n약관 동의가 필요합니다.")
                .font(.system(size: 22, weight: .bold))
                .foregroundColor(Color(hex: 0x78350F))
                .lineSpacing(6)
                .padding(.top, 56)
                .padding(.bottom, 32)

            VStack(alignment: .leading, spacing: 14) {
                Button(action: {
                    let target = !allAgreed
                    term1 = target
                    term2 = target
                    term3 = target
                }) {
                    HStack(spacing: 10) {
                        Image(systemName: allAgreed ? "checkmark.square.fill" : "square")
                            .font(.title3)
                            .foregroundColor(allAgreed ? BaldongTheme.accentAmber : .gray)
                        Text("약관 전체동의")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundColor(BaldongTheme.textPrimary)
                        Spacer()
                    }
                }
                .buttonStyle(.plain)

                Divider()

                termRow(title: "[필수] 서비스 이용약관 동의", checked: $term1)
                termRow(title: "[필수] 개인정보 수집 및 이용 동의", checked: $term2)
                termRow(title: "[필수] 위치기반 서비스 이용약관 동의", checked: $term3)
            }
            .baldongCard(borderColor: BaldongTheme.border, cornerRadius: 14, padding: 18)

            Spacer()

            Button(action: {
                if allAgreed { store.completeTermsAgreement() }
            }) {
                Text("동의하고 시작하기")
                    .font(.system(size: 16, weight: .bold))
                    .foregroundColor(.white)
                    .frame(maxWidth: .infinity)
                    .frame(height: 54)
                    .background(allAgreed ? BaldongTheme.accentAmber : Color.gray.opacity(0.45))
                    .cornerRadius(12)
            }
            .disabled(!allAgreed)
            .padding(.bottom, 32)
        }
        .padding(.horizontal, 24)
        .background(BaldongTheme.background.ignoresSafeArea())
    }

    private func termRow(title: String, checked: Binding<Bool>) -> some View {
        Button(action: { checked.wrappedValue.toggle() }) {
            HStack(spacing: 10) {
                Image(systemName: checked.wrappedValue ? "checkmark.square.fill" : "square")
                    .font(.body)
                    .foregroundColor(checked.wrappedValue ? BaldongTheme.accentAmber : .gray)
                Text(title)
                    .font(.system(size: 14))
                    .foregroundColor(BaldongTheme.textPrimary)
                Spacer()
            }
        }
        .buttonStyle(.plain)
    }
}

// MARK: - 3. iOS 로그인 화면 (Apple 로그인 + 카카오 로그인 2종 전용 + 발동 로고 5회 터치 시 가드/관리자 모드 개방)
struct LoginView: View {
    @EnvironmentObject private var store: BaldongAppStore
    @State private var logoTapCount: Int = 0
    @State private var isStaffModeUnlocked: Bool = false

    @State private var currentAppleNonce: String = ""
    @State private var isAuthProcessing: Bool = false
    @State private var memberError: String = ""
    @State private var showKakaoLoginSheet: Bool = false
    @State private var showAppleFallbackSheet: Bool = false

    @State private var staffId: String = ""
    @State private var staffPw: String = ""
    @State private var staffError: String = ""

    var body: some View {
        ScrollViewReader { scrollProxy in
            ScrollView {
                VStack(spacing: 16) {
                    Spacer(minLength: 42)

                    // 대표 원형 로고 (5회 연속 터치 시 가드/관리자 업무 로그인 활성화 — Android LoginScreen 1:1)
                    Button(action: {
                        logoTapCount += 1
                        if logoTapCount >= 5 {
                            logoTapCount = 0
                            let nextUnlocked = !isStaffModeUnlocked
                            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                            withAnimation { isStaffModeUnlocked = nextUnlocked }
                            store.showToast(
                                nextUnlocked
                                    ? "👨‍✈️ [업무 모드 활성화] 가드 및 관리자 로그인 메뉴가 열렸습니다."
                                    : "🔒 가드 및 관리자 로그인 메뉴가 숨김 처리되었습니다."
                            )
                            if nextUnlocked {
                                DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
                                    withAnimation {
                                        scrollProxy.scrollTo("staffLoginSection", anchor: .bottom)
                                    }
                                }
                            }
                        }
                    }) {
                        BaldongLogoView(size: 92)
                            .contentShape(Circle())
                    }
                    .buttonStyle(.plain)

                    VStack(spacing: 4) {
                        Text("발자국동행")
                            .font(.system(size: 28, weight: .bold))
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text("반려동물과 함께 걷는 따뜻한 길 🐾")
                            .font(.system(size: 13, weight: .bold))
                            .foregroundColor(BaldongTheme.accentOrange)
                    }
                    .padding(.bottom, 18)

                    // 1. iOS 전용 회원 로그인 카드 (Apple 로그인 + 카카오 로그인 2종)
                    VStack(spacing: 12) {
                        Text("회원 로그인")
                            .font(.system(size: 16.5, weight: .bold))
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text("카카오톡 또는 Apple 계정으로 간편하게 시작하세요.")
                            .font(.system(size: 12))
                            .foregroundColor(.gray)
                            .multilineTextAlignment(.center)
                            .padding(.bottom, 4)

                        if isAuthProcessing {
                            HStack(spacing: 8) {
                                ProgressView()
                                Text("계정 정보를 확인하는 중...")
                                    .font(.system(size: 13, weight: .semibold))
                                    .foregroundColor(BaldongTheme.textSecondary)
                            }
                            .padding(.vertical, 8)
                        }

                        // 1) 💬 카카오톡으로 간편 로그인 (카카오 브랜드 옐로우 #FEE500)
                        Button(action: { showKakaoLoginSheet = true }) {
                            HStack(spacing: 8) {
                                Text("💬")
                                    .font(.system(size: 16))
                                Text("카카오톡으로 간편 로그인")
                                    .font(.system(size: 15, weight: .bold))
                            }
                            .foregroundColor(Color(hex: 0x191919))
                            .frame(maxWidth: .infinity)
                            .frame(height: 50)
                            .background(Color(hex: 0xFEE500))
                            .cornerRadius(12)
                        }
                        .disabled(isAuthProcessing)

                        // 2) 🍎 Apple로 로그인 (Apple 공식 SignInWithAppleButton)
                        SignInWithAppleButton(.signIn) { request in
                            let nonce = AppleSignInHelper.randomNonceString()
                            currentAppleNonce = nonce
                            request.requestedScopes = [.fullName, .email]
                            request.nonce = AppleSignInHelper.sha256(nonce)
                        } onCompletion: { result in
                            handleAppleSignInResult(result)
                        }
                        .signInWithAppleButtonStyle(.black)
                        .frame(maxWidth: .infinity)
                        .frame(height: 50)
                        .cornerRadius(12)
                        .disabled(isAuthProcessing)

                        if !memberError.isEmpty {
                            Text(memberError)
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.accentRed)
                                .frame(maxWidth: .infinity, alignment: .leading)
                        }

                        Divider().padding(.vertical, 4)

                        HStack(spacing: 6) {
                            Text("아직 회원이 아니신가요?")
                                .font(.system(size: 12.5))
                                .foregroundColor(.gray)
                            Button(action: {
                                store.pendingSocialSignUp = nil
                                store.currentScreen = .signUp
                            }) {
                                Text("1초 간편 회원가입")
                                    .font(.system(size: 13, weight: .bold))
                                    .foregroundColor(BaldongTheme.accentSky)
                            }
                        }

                        Button(action: {
                            store.enterGuestMode()
                        }) {
                            Text("로그인 없이 요금·병원 먼저 둘러보기")
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundColor(BaldongTheme.textBody)
                                .frame(maxWidth: .infinity)
                                .frame(height: 44)
                                .background(BaldongTheme.softCardBg)
                                .cornerRadius(10)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 10)
                                        .stroke(BaldongTheme.softSlateBorder, lineWidth: 1)
                                )
                        }
                        .buttonStyle(.plain)
                    }
                    .baldongCard(borderColor: BaldongTheme.border, cornerRadius: 16, padding: 20)

                    // 2. 가드 / 총괄 관리자 전용 로그인 (로고 5회 터치 시 표시 — Android 동일)
                    if isStaffModeUnlocked {
                        VStack(alignment: .leading, spacing: 10) {
                            HStack {
                                Text("👨‍✈️ 현장 가드 / 총괄 관리자 전용")
                                    .font(.system(size: 12, weight: .bold))
                                    .foregroundColor(BaldongTheme.accentSky)
                                Spacer()
                                Button("숨기기 ✕") {
                                    withAnimation { isStaffModeUnlocked = false }
                                }
                                .font(.system(size: 11))
                                .foregroundColor(.gray)
                            }

                            VStack(alignment: .leading, spacing: 10) {
                                Text("🔐 가드 계정 인증")
                                    .font(.system(size: 13, weight: .bold))
                                    .foregroundColor(BaldongTheme.textPrimary)

                                TextField("가드 · 관리자 아이디 입력", text: $staffId)
                                    .textInputAutocapitalization(.never)
                                    .autocorrectionDisabled()
                                    .padding(10)
                                    .background(Color.white)
                                    .cornerRadius(8)
                                    .overlay(RoundedRectangle(cornerRadius: 8).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))

                                SecureField("비밀번호", text: $staffPw)
                                    .padding(10)
                                    .background(Color.white)
                                    .cornerRadius(8)
                                    .overlay(RoundedRectangle(cornerRadius: 8).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))

                                if !staffError.isEmpty {
                                    Text(staffError)
                                        .font(.caption.bold())
                                        .foregroundColor(BaldongTheme.accentRed)
                                }

                                Button(action: handleStaffLogin) {
                                    Text("가드 로그인")
                                        .font(.system(size: 14, weight: .bold))
                                        .foregroundColor(.white)
                                        .frame(maxWidth: .infinity)
                                        .frame(height: 44)
                                        .background(BaldongTheme.textPrimary)
                                        .cornerRadius(10)
                                }
                            }
                            .padding(16)
                            .background(BaldongTheme.softSlateBg)
                            .cornerRadius(16)
                        }
                        .padding(.top, 6)
                        .id("staffLoginSection")
                    }

                    Spacer(minLength: 28)
                }
                .padding(.horizontal, 24)
            }
            .scrollDismissesKeyboard(.interactively)
        }
        .background(BaldongTheme.background.ignoresSafeArea())
        .onAppear {
            FirebaseSyncService.shared.fetchGuardAccountsOnce {}
        }
        .sheet(isPresented: $showKakaoLoginSheet) {
            KakaoLoginSheet(
                initialEmail: store.profile.userEmail,
                initialName: store.profile.ownerName,
                onSubmit: { email, name in
                    completeSocialLogin(
                        provider: "Kakao",
                        userId: email,
                        email: email,
                        displayName: name
                    )
                },
                onGoSignUp: { email, name in
                    store.pendingSocialSignUp = SocialAuthPrefill(
                        provider: "Kakao",
                        userId: email,
                        email: email,
                        ownerName: name
                    )
                    store.currentScreen = .signUp
                }
            )
        }
        .sheet(isPresented: $showAppleFallbackSheet) {
            AppleFallbackAuthSheet(
                initialEmail: store.profile.userEmail,
                initialName: store.profile.ownerName,
                onSubmit: { email, name in
                    completeSocialLogin(
                        provider: "Apple",
                        userId: email.isEmpty ? "apple_\(Int(Date().timeIntervalSince1970))" : email,
                        email: email,
                        displayName: name
                    )
                },
                onGoSignUp: { email, name in
                    store.pendingSocialSignUp = SocialAuthPrefill(
                        provider: "Apple",
                        userId: email,
                        email: email,
                        ownerName: name
                    )
                    store.currentScreen = .signUp
                }
            )
        }
    }

    // MARK: - Apple 공식 인증 결과 처리
    private func handleAppleSignInResult(_ result: Result<ASAuthorization, Error>) {
        memberError = ""
        switch result {
        case .success(let auth):
            guard let credential = auth.credential as? ASAuthorizationAppleIDCredential else {
                memberError = "Apple 인증 정보를 불러오지 못했습니다."
                return
            }
            let appleUserId = credential.user
            let given = credential.fullName?.givenName ?? ""
            let family = credential.fullName?.familyName ?? ""
            let combinedName = "\(family)\(given)".trimmingCharacters(in: .whitespacesAndNewlines)

            let resolvedEmail = (credential.email?.isEmpty == false)
                ? (credential.email ?? "")
                : AppleSignInHelper.cachedEmail(userId: appleUserId)
            let resolvedName = !combinedName.isEmpty
                ? combinedName
                : AppleSignInHelper.cachedName(userId: appleUserId)

            AppleSignInHelper.cacheAppleProfile(
                userId: appleUserId,
                email: resolvedEmail,
                name: resolvedName
            )

            let lookupId = resolvedEmail.isEmpty ? "apple_\(appleUserId)" : resolvedEmail
            let finalName = resolvedName.isEmpty ? "Apple 보호자" : resolvedName

            if let tokenData = credential.identityToken,
               let idToken = String(data: tokenData, encoding: .utf8),
               !currentAppleNonce.isEmpty {
                isAuthProcessing = true
                FirebaseSyncService.shared.signInWithApple(idToken: idToken, rawNonce: currentAppleNonce) { _ in
                    DispatchQueue.main.async {
                        self.completeSocialLogin(
                            provider: "Apple",
                            userId: lookupId,
                            email: resolvedEmail,
                            displayName: finalName
                        )
                    }
                }
            } else {
                completeSocialLogin(
                    provider: "Apple",
                    userId: lookupId,
                    email: resolvedEmail,
                    displayName: finalName
                )
            }

        case .failure(let error):
            let nsErr = error as NSError
            if nsErr.domain == ASAuthorizationError.errorDomain && nsErr.code == ASAuthorizationError.canceled.rawValue {
                return // 사용자가 직접 취소
            }
            // 무료 개인 개발자 계정 등 Xcode Sign in with Apple 권한 미활성화(code 1000) 시 간편 Apple 인증 시트로 자연 전환
            showAppleFallbackSheet = true
        }
    }

    // MARK: - 카카오 / Apple 공통 Firestore 계정 조회 및 로그인 완료
    private func completeSocialLogin(provider: String, userId: String, email: String, displayName: String) {
        let cleanId = userId.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanEmail = email.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanName = displayName.trimmingCharacters(in: .whitespacesAndNewlines)
        let providerLabel = provider == "Apple" ? "Apple" : "카카오"

        if store.isCloudConnected && !cleanId.isEmpty {
            isAuthProcessing = true
            FirebaseSyncService.shared.checkUserExists(userId: cleanId) { exists, data in
                DispatchQueue.main.async {
                    self.isAuthProcessing = false
                    if exists, let d = data {
                        let isSameLocalUser = !self.store.profile.userId.isEmpty &&
                            self.store.profile.userId.caseInsensitiveCompare(cleanId) == .orderedSame
                        let rawOwnerReal = ((d["ownerRealName"] as? String) ?? "")
                            .trimmingCharacters(in: .whitespacesAndNewlines)
                        let rawCloudName = ((d["name"] as? String) ?? "")
                            .trimmingCharacters(in: .whitespacesAndNewlines)
                        let validReal = (!rawOwnerReal.isEmpty && rawOwnerReal != "홍길동") ? rawOwnerReal : ""
                        let validCloud = (!rawCloudName.isEmpty && rawCloudName != "홍길동") ? rawCloudName : ""
                        let validClean = (!cleanName.isEmpty && cleanName != "홍길동") ? cleanName : ""
                        let name = !validReal.isEmpty
                            ? validReal
                            : (!validCloud.isEmpty ? validCloud : (!validClean.isEmpty ? validClean : "\(providerLabel) 보호자"))
                        let rawPhone = ((d["phone"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                        let phone = !rawPhone.isEmpty ? rawPhone : (isSameLocalUser ? self.store.profile.ownerPhone : "")
                        let rawRoad = ((d["address"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                        let rawFull = ((d["fullAddress"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                        let resolvedCloudAddr = !rawRoad.isEmpty ? rawRoad : rawFull
                        let addr = !resolvedCloudAddr.isEmpty ? resolvedCloudAddr : (isSameLocalUser ? self.store.profile.pickupAddress : "")
                        let rawDetail = ((d["detailAddress"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                        let detail = !rawDetail.isEmpty ? rawDetail : (isSameLocalUser ? self.store.profile.detailAddress : "")
                        let pts = (d["points"] as? Int) ?? (d["points"] as? NSNumber)?.intValue
                        let lastRoulette = d["lastRouletteDate"] as? String
                        let referralRedeemed = d["referralRedeemed"] as? Bool
                        let storeReviewClaimed = d["storeReviewClaimed"] as? Bool
                        self.store.completeMemberLogin(
                            userId: cleanId,
                            email: cleanEmail.isEmpty ? cleanId : cleanEmail,
                            ownerName: name,
                            phone: phone,
                            address: addr,
                            detailAddress: detail,
                            provider: provider,
                            points: pts,
                            lastRouletteDate: lastRoulette,
                            referralRedeemed: referralRedeemed,
                            storeReviewClaimed: storeReviewClaimed
                        )
                        self.store.showToast("🎉 [\(providerLabel)] \(name) 보호자님, 환영합니다!")
                    } else {
                        let resolvedName = cleanName.isEmpty
                            ? (cleanEmail.components(separatedBy: "@").first ?? "\(providerLabel) 보호자")
                            : cleanName
                        self.store.completeMemberLogin(
                            userId: cleanId.isEmpty ? "\(provider.lowercased())_\(Int(Date().timeIntervalSince1970))" : cleanId,
                            email: cleanEmail,
                            ownerName: resolvedName,
                            phone: "",
                            address: "",
                            detailAddress: "",
                            provider: provider,
                            points: 1000
                        )
                        self.store.showToast("🎉 [\(providerLabel)] \(resolvedName) 보호자님, 환영합니다! (+1,000P)")
                    }
                }
            }
        } else {
            isAuthProcessing = false
            let resolvedName = cleanName.isEmpty
                ? (cleanEmail.isEmpty ? "\(providerLabel) 보호자" : (cleanEmail.components(separatedBy: "@").first ?? "\(providerLabel) 보호자"))
                : cleanName
            store.completeMemberLogin(
                userId: cleanId.isEmpty ? "\(provider.lowercased())_\(Int(Date().timeIntervalSince1970))" : cleanId,
                email: cleanEmail,
                ownerName: resolvedName,
                phone: store.profile.ownerPhone,
                address: store.profile.pickupAddress,
                detailAddress: store.profile.detailAddress,
                provider: provider,
                points: max(store.profile.points, 1000)
            )
            store.showToast("🎉 [\(providerLabel)] \(resolvedName) 보호자님, 환영합니다!")
        }
    }

    private func handleStaffLogin() {
        let trimmedId = staffId.trimmingCharacters(in: .whitespacesAndNewlines)
        let trimmedPw = staffPw.trimmingCharacters(in: .whitespacesAndNewlines)
        staffError = ""

        if let adminName = AuthSecurityHelper.verifyAdmin(id: trimmedId, password: trimmedPw) {
            FirebaseSyncService.shared.signInStaffEmail("\(trimmedId)@baldong.com", password: trimmedPw) { _ in
                DispatchQueue.main.async {
                    self.store.completeAdminLogin(adminName: adminName)
                    self.store.showToast("👑 총괄 대표 관리자 (\(adminName)) 로그인 완료!")
                }
            }
            return
        }

        if let guardProf = AuthSecurityHelper.verifyGuard(id: trimmedId, password: trimmedPw) {
            FirebaseSyncService.shared.signInStaffEmail("\(trimmedId)@baldong.com", password: trimmedPw) { _ in
                DispatchQueue.main.async {
                    self.store.completeGuardLogin(guardProfile: guardProf)
                    self.store.showToast("👨‍✈️ 담당 가드(\(guardProf.name)) 인증 완료!")
                }
            }
            return
        }

        FirebaseSyncService.shared.fetchGuardAccountsOnce {
            DispatchQueue.main.async {
                if let guardProf = AuthSecurityHelper.verifyGuard(id: trimmedId, password: trimmedPw) {
                    FirebaseSyncService.shared.signInStaffEmail("\(guardProf.id)@baldong.com", password: trimmedPw) { _ in
                        DispatchQueue.main.async {
                            self.store.completeGuardLogin(guardProfile: guardProf)
                            self.store.showToast("👨‍✈️ 담당 가드(\(guardProf.name)) 인증 완료!")
                        }
                    }
                } else {
                    self.staffError = "❌ 아이디 또는 비밀번호가 일치하지 않습니다."
                }
            }
        }
    }
}

// MARK: - 카카오 계정 간편 로그인 시트
private struct KakaoLoginSheet: View {
    let initialEmail: String
    let initialName: String
    let onSubmit: (String, String) -> Void
    let onGoSignUp: (String, String) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var kakaoEmail: String = ""
    @State private var kakaoNickname: String = ""
    @State private var validationError: String = ""

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    VStack(spacing: 6) {
                        Text("💬")
                            .font(.system(size: 40))
                        Text("카카오톡으로 간편 로그인")
                            .font(.system(size: 18, weight: .heavy))
                            .foregroundColor(Color(hex: 0x191919))
                        Text("안드로이드에서 가입한 카카오 이메일을 입력하면 포인트·예약 내역이 100% 연동됩니다.")
                            .font(.system(size: 12))
                            .foregroundColor(BaldongTheme.textSecondary)
                            .multilineTextAlignment(.center)
                    }
                    .padding(.top, 8)

                    VStack(alignment: .leading, spacing: 10) {
                        Text("카카오 계정 이메일")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.textBody)
                        TextField("예: example@kakao.com", text: $kakaoEmail)
                            .keyboardType(.emailAddress)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                            .padding(11)
                            .background(Color.white)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))

                        Text("보호자 성함 / 닉네임 (선택)")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.textBody)
                        TextField("예: 홍길동", text: $kakaoNickname)
                            .padding(11)
                            .background(Color.white)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))

                        if !validationError.isEmpty {
                            Text(validationError)
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.accentRed)
                        }

                        Button {
                            let email = kakaoEmail.trimmingCharacters(in: .whitespacesAndNewlines)
                            let name = kakaoNickname.trimmingCharacters(in: .whitespacesAndNewlines)
                            guard AuthSecurityHelper.isValidEmail(email) else {
                                validationError = "정확한 카카오 이메일 주소를 입력해 주세요. (예: hong@kakao.com)"
                                return
                            }
                            validationError = ""
                            dismiss()
                            onSubmit(email, name)
                        } label: {
                            Text("💬 카카오 계정으로 로그인")
                                .font(.system(size: 15, weight: .bold))
                                .foregroundColor(Color(hex: 0x191919))
                                .frame(maxWidth: .infinity)
                                .frame(height: 48)
                                .background(Color(hex: 0xFEE500))
                                .cornerRadius(12)
                        }
                        .padding(.top, 4)

                        Button {
                            let email = kakaoEmail.trimmingCharacters(in: .whitespacesAndNewlines)
                            let name = kakaoNickname.trimmingCharacters(in: .whitespacesAndNewlines)
                            dismiss()
                            onGoSignUp(email, name)
                        } label: {
                            Text("처음 이용하시나요? 카카오로 신규 회원가입 (+1,000P)")
                                .font(.system(size: 12.5, weight: .bold))
                                .foregroundColor(BaldongTheme.accentSky)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 8)
                        }
                    }
                    .baldongCard()
                }
                .padding(18)
            }
            .scrollDismissesKeyboard(.interactively)
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("카카오 로그인")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
            .onAppear {
                if kakaoEmail.isEmpty { kakaoEmail = initialEmail }
                if kakaoNickname.isEmpty { kakaoNickname = initialName }
            }
        }
    }
}

// MARK: - Apple ID 테스트 폴백 시트 (무료 개인 개발자 서명 환경에서 Sign in with Apple 권한 미활성화 시 안전 동작)
private struct AppleFallbackAuthSheet: View {
    let initialEmail: String
    let initialName: String
    let onSubmit: (String, String) -> Void
    let onGoSignUp: (String, String) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var appleEmail: String = ""
    @State private var appleName: String = ""
    @State private var validationError: String = ""

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    VStack(spacing: 6) {
                        Image(systemName: "apple.logo")
                            .font(.system(size: 36))
                            .foregroundColor(.black)
                        Text("Apple ID로 로그인")
                            .font(.system(size: 18, weight: .heavy))
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text("Apple 계정 이메일로 간편하고 안전하게 발자국동행에 로그인할 수 있습니다.")
                            .font(.system(size: 11.5))
                            .foregroundColor(BaldongTheme.textSecondary)
                            .multilineTextAlignment(.center)
                    }
                    .padding(.top, 8)

                    VStack(alignment: .leading, spacing: 10) {
                        Text("Apple ID 이메일")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.textBody)
                        TextField("예: example@icloud.com", text: $appleEmail)
                            .keyboardType(.emailAddress)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                            .padding(11)
                            .background(Color.white)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))

                        Text("보호자 성함")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.textBody)
                        TextField("예: 홍길동", text: $appleName)
                            .padding(11)
                            .background(Color.white)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))

                        if !validationError.isEmpty {
                            Text(validationError)
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.accentRed)
                        }

                        Button {
                            let email = appleEmail.trimmingCharacters(in: .whitespacesAndNewlines)
                            let name = appleName.trimmingCharacters(in: .whitespacesAndNewlines)
                            guard AuthSecurityHelper.isValidEmail(email) else {
                                validationError = "정확한 Apple ID 이메일을 입력해 주세요. (예: hong@icloud.com)"
                                return
                            }
                            validationError = ""
                            dismiss()
                            onSubmit(email, name)
                        } label: {
                            HStack(spacing: 6) {
                                Image(systemName: "apple.logo")
                                Text("Apple 계정으로 계속하기")
                            }
                            .font(.system(size: 15, weight: .bold))
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .frame(height: 48)
                            .background(Color.black)
                            .cornerRadius(12)
                        }
                        .padding(.top, 4)

                        Button {
                            let email = appleEmail.trimmingCharacters(in: .whitespacesAndNewlines)
                            let name = appleName.trimmingCharacters(in: .whitespacesAndNewlines)
                            dismiss()
                            onGoSignUp(email, name)
                        } label: {
                            Text("Apple 계정으로 신규 회원가입 (+1,000P)")
                                .font(.system(size: 12.5, weight: .bold))
                                .foregroundColor(BaldongTheme.accentSky)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 8)
                        }
                    }
                    .baldongCard()
                }
                .padding(18)
            }
            .scrollDismissesKeyboard(.interactively)
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("Apple 로그인")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
            .onAppear {
                if appleEmail.isEmpty { appleEmail = initialEmail }
                if appleName.isEmpty { appleName = initialName }
            }
        }
    }
}

// MARK: - 4. iOS 1초 간편 회원가입 화면 (카카오 회원가입 + Apple 회원가입 2종 지원)
struct SignUpView: View {
    @EnvironmentObject private var store: BaldongAppStore
    @State private var selectedProvider: String = "Kakao" // "Kakao" or "Apple"
    @State private var socialUserId: String = ""
    @State private var currentAppleNonce: String = ""
    @State private var ownerName: String = ""
    @State private var email: String = ""
    @State private var phone: String = ""
    @State private var address: String = ""
    @State private var detailAddress: String = ""
    @State private var showAddressSearch: Bool = false
    @State private var errorMsg: String = ""

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    VStack(spacing: 6) {
                        BaldongLogoView(size: 64)
                        Text("1초 간편 회원가입")
                            .font(.system(size: 20, weight: .bold))
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text("신규 가입 시 웰컴 포인트 1,000P 즉시 지급!")
                            .font(.system(size: 12, weight: .bold))
                            .foregroundColor(BaldongTheme.accentAmber)
                    }
                    .padding(.top, 10)

                    // 1. 소셜 가입 방식 선택 카드 (카카오 / Apple 2종)
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            Text("가입 연동 계정 선택")
                                .font(.system(size: 13.5, weight: .bold))
                                .foregroundColor(BaldongTheme.textPrimary)
                            Spacer()
                            Text(selectedProvider == "Apple" ? "🍎 Apple 가입" : "💬 카카오 가입")
                                .font(.system(size: 11, weight: .bold))
                                .foregroundColor(selectedProvider == "Apple" ? .white : Color(hex: 0x191919))
                                .padding(.horizontal, 8)
                                .padding(.vertical, 3)
                                .background(selectedProvider == "Apple" ? Color.black : Color(hex: 0xFEE500))
                                .cornerRadius(6)
                        }

                        // 카카오 회원가입 선택 버튼
                        Button {
                            selectedProvider = "Kakao"
                            store.showToast("💬 카카오 계정 회원가입 모드가 선택되었습니다.")
                        } label: {
                            HStack(spacing: 6) {
                                Text("💬")
                                Text("카카오로 간편 회원가입")
                                    .font(.system(size: 14, weight: .bold))
                            }
                            .foregroundColor(Color(hex: 0x191919))
                            .frame(maxWidth: .infinity)
                            .frame(height: 46)
                            .background(Color(hex: 0xFEE500))
                            .cornerRadius(11)
                            .overlay(
                                RoundedRectangle(cornerRadius: 11)
                                    .stroke(selectedProvider == "Kakao" ? Color(hex: 0x191919) : Color.clear, lineWidth: 2)
                            )
                        }
                        .buttonStyle(.plain)

                        // Apple 공식 회원가입 버튼
                        SignInWithAppleButton(.signUp) { request in
                            let nonce = AppleSignInHelper.randomNonceString()
                            currentAppleNonce = nonce
                            request.requestedScopes = [.fullName, .email]
                            request.nonce = AppleSignInHelper.sha256(nonce)
                        } onCompletion: { result in
                            handleAppleSignUpResult(result)
                        }
                        .signInWithAppleButtonStyle(.black)
                        .frame(maxWidth: .infinity)
                        .frame(height: 46)
                        .cornerRadius(11)
                        .overlay(
                            RoundedRectangle(cornerRadius: 11)
                                .stroke(selectedProvider == "Apple" ? BaldongTheme.accentSky : Color.clear, lineWidth: 2)
                        )
                    }
                    .baldongCard()

                    // 2. 보호자 기본 정보 입력 카드
                    VStack(alignment: .leading, spacing: 12) {
                        fieldLabel("보호자 실명 (필수)")
                        TextField("예: 홍길동", text: $ownerName)
                            .textFieldStyle(.roundedBorder)

                        fieldLabel(selectedProvider == "Apple" ? "Apple ID 이메일 (필수)" : "카카오 이메일 계정 (필수 · 안드로이드 동일 연동)")
                        TextField(selectedProvider == "Apple" ? "예: example@icloud.com" : "예: example@kakao.com", text: $email)
                            .keyboardType(.emailAddress)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                            .textFieldStyle(.roundedBorder)

                        fieldLabel("휴대폰 번호 (필수)")
                        TextField("010-0000-0000", text: $phone)
                            .keyboardType(.phonePad)
                            .textFieldStyle(.roundedBorder)

                        HStack {
                            fieldLabel("자택 도로명 주소")
                            Spacer()
                            Button("🔍 주소 검색") { showAddressSearch = true }
                                .font(.caption.bold())
                                .padding(.horizontal, 10)
                                .padding(.vertical, 5)
                                .background(BaldongTheme.accentSky)
                                .foregroundColor(.white)
                                .cornerRadius(8)
                        }
                        TextField("부산광역시 ...", text: $address)
                            .textFieldStyle(.roundedBorder)

                        fieldLabel("상세 주소 (동/호수)")
                        TextField("예: 101동 1502호", text: $detailAddress)
                            .textFieldStyle(.roundedBorder)

                        if !errorMsg.isEmpty {
                            Text(errorMsg)
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.accentRed)
                        }

                        Button(action: submitSignUp) {
                            Text(selectedProvider == "Apple" ? "🍎 Apple 가입 완료 및 1,000P 받기" : "💬 카카오 가입 완료 및 1,000P 받기")
                                .font(.system(size: 15, weight: .bold))
                                .foregroundColor(selectedProvider == "Apple" ? .white : Color(hex: 0x191919))
                                .frame(maxWidth: .infinity)
                                .frame(height: 50)
                                .background(selectedProvider == "Apple" ? Color.black : Color(hex: 0xFEE500))
                                .cornerRadius(12)
                        }
                        .padding(.top, 6)
                    }
                    .baldongCard()
                }
                .padding(16)
            }
            .scrollDismissesKeyboard(.interactively)
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("회원가입")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("← 로그인") {
                        store.pendingSocialSignUp = nil
                        store.currentScreen = .login
                    }
                }
            }
            .baldongKeyboardDoneToolbar()
            .onAppear {
                if let pre = store.pendingSocialSignUp {
                    selectedProvider = pre.provider
                    socialUserId = pre.userId
                    if !pre.email.isEmpty { email = pre.email }
                    if !pre.ownerName.isEmpty { ownerName = pre.ownerName }
                }
            }
            .sheet(isPresented: $showAddressSearch) {
                KakaoAddressSearchSheet { zip, road in
                    let cleanZip = zip.trimmingCharacters(in: .whitespacesAndNewlines)
                    let cleanRoad = road.trimmingCharacters(in: .whitespacesAndNewlines)
                    address = cleanZip.isEmpty ? cleanRoad : "[\(cleanZip)] \(cleanRoad)"
                }
            }
        }
    }

    private func handleAppleSignUpResult(_ result: Result<ASAuthorization, Error>) {
        selectedProvider = "Apple"
        switch result {
        case .success(let auth):
            guard let credential = auth.credential as? ASAuthorizationAppleIDCredential else { return }
            let uid = credential.user
            let given = credential.fullName?.givenName ?? ""
            let family = credential.fullName?.familyName ?? ""
            let combinedName = "\(family)\(given)".trimmingCharacters(in: .whitespacesAndNewlines)

            let resolvedEmail = (credential.email?.isEmpty == false)
                ? (credential.email ?? "")
                : AppleSignInHelper.cachedEmail(userId: uid)
            let resolvedName = !combinedName.isEmpty
                ? combinedName
                : AppleSignInHelper.cachedName(userId: uid)

            AppleSignInHelper.cacheAppleProfile(userId: uid, email: resolvedEmail, name: resolvedName)
            socialUserId = resolvedEmail.isEmpty ? "apple_\(uid)" : resolvedEmail
            if !resolvedEmail.isEmpty { email = resolvedEmail }
            if !resolvedName.isEmpty { ownerName = resolvedName }

            if let tokenData = credential.identityToken,
               let idToken = String(data: tokenData, encoding: .utf8),
               !currentAppleNonce.isEmpty {
                FirebaseSyncService.shared.signInWithApple(idToken: idToken, rawNonce: currentAppleNonce) { _ in }
            }
            store.showToast("🍎 Apple 계정이 연동되었습니다! 아래 정보 입력 후 가입을 완료해 주세요.")

        case .failure(let error):
            let nsErr = error as NSError
            if nsErr.domain == ASAuthorizationError.errorDomain && nsErr.code == ASAuthorizationError.canceled.rawValue {
                return
            }
            // 무료 개인 서명 환경에서는 Apple 가입 모드로만 전환해 바로 입력 완료 가능
            store.showToast("🍎 Apple 회원가입 모드가 선택되었습니다. 아래 이메일/성함을 입력해 주세요.")
        }
    }

    private func fieldLabel(_ text: String) -> some View {
        Text(text)
            .font(.system(size: 12, weight: .bold))
            .foregroundColor(BaldongTheme.textBody)
    }

    private func submitSignUp() {
        let cleanName = ownerName.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanEmail = email.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanPhone = phone.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanAddr = address.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanDetail = detailAddress.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanName.isEmpty else { errorMsg = "보호자 실명을 입력해 주세요."; return }
        guard AuthSecurityHelper.isValidEmail(cleanEmail) else {
            errorMsg = "올바른 이메일 계정을 입력해 주세요."
            return
        }
        guard !cleanPhone.isEmpty else { errorMsg = "휴대폰 번호를 입력해 주세요."; return }
        errorMsg = ""

        let finalUid = socialUserId.isEmpty ? cleanEmail : socialUserId
        let providerLabel = selectedProvider == "Apple" ? "Apple" : "카카오"
        let providerValue = selectedProvider

        if store.isCloudConnected {
            FirebaseSyncService.shared.checkUserExists(userId: finalUid) { exists, data in
                DispatchQueue.main.async {
                    let existingPoints = (data?["points"] as? Int) ?? (data?["points"] as? NSNumber)?.intValue
                    let resolvedPoints = exists ? existingPoints : 1000
                    let lastRoulette = data?["lastRouletteDate"] as? String
                    let referralRedeemed = data?["referralRedeemed"] as? Bool
                    let storeReviewClaimed = data?["storeReviewClaimed"] as? Bool
                    self.store.pendingSocialSignUp = nil
                    self.store.completeMemberLogin(
                        userId: finalUid,
                        email: cleanEmail,
                        ownerName: cleanName,
                        phone: cleanPhone,
                        address: cleanAddr,
                        detailAddress: cleanDetail,
                        provider: providerValue,
                        points: resolvedPoints,
                        lastRouletteDate: lastRoulette,
                        referralRedeemed: referralRedeemed,
                        storeReviewClaimed: storeReviewClaimed
                    )
                    self.store.showToast(
                        exists
                            ? "🎉 [\(providerLabel)] 기존 회원 정보와 포인트가 안전하게 연동되었습니다!"
                            : "🎉 [\(providerLabel)] 회원가입 및 웰컴 1,000P 적립 완료!"
                    )
                }
            }
        } else {
            store.pendingSocialSignUp = nil
            store.completeMemberLogin(
                userId: finalUid,
                email: cleanEmail,
                ownerName: cleanName,
                phone: cleanPhone,
                address: cleanAddr,
                detailAddress: cleanDetail,
                provider: providerValue,
                points: 1000
            )
            store.showToast("🎉 [\(providerLabel)] 회원가입 및 웰컴 1,000P 적립 완료!")
        }
    }
}

// MARK: - 5. 홈 상단 발동 로고 5회 터치 시 즉시 열리는 가드/관리자 전환 시트
struct StaffQuickLoginSheet: View {
    @EnvironmentObject private var store: BaldongAppStore
    @Environment(\.dismiss) private var dismiss

    @State private var staffId: String = ""
    @State private var staffPw: String = ""
    @State private var staffError: String = ""

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    HStack(spacing: 10) {
                        BaldongLogoView(size: 48)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("👨‍✈️ 현장 가드 / 총괄 관리자 전용")
                                .font(.system(size: 15, weight: .bold))
                                .foregroundColor(BaldongTheme.accentSky)
                            Text("가드 또는 관리자 계정으로 인증하면 즉시 업무 모드로 전환됩니다.")
                                .font(.system(size: 11.5))
                                .foregroundColor(BaldongTheme.textSecondary)
                        }
                    }

                    VStack(alignment: .leading, spacing: 10) {
                        Text("🔐 가드 계정 인증")
                            .font(.system(size: 13.5, weight: .bold))
                            .foregroundColor(BaldongTheme.textPrimary)

                        TextField("가드 · 관리자 아이디 입력", text: $staffId)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                            .padding(11)
                            .background(Color.white)
                            .cornerRadius(9)
                            .overlay(RoundedRectangle(cornerRadius: 9).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))

                        SecureField("비밀번호", text: $staffPw)
                            .padding(11)
                            .background(Color.white)
                            .cornerRadius(9)
                            .overlay(RoundedRectangle(cornerRadius: 9).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))

                        if !staffError.isEmpty {
                            Text(staffError)
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.accentRed)
                        }

                        Button(action: handleStaffLogin) {
                            Text("가드 로그인")
                                .font(.system(size: 14.5, weight: .bold))
                                .foregroundColor(.white)
                                .frame(maxWidth: .infinity)
                                .frame(height: 46)
                                .background(BaldongTheme.textPrimary)
                                .cornerRadius(10)
                        }
                    }
                    .padding(16)
                    .background(BaldongTheme.softSlateBg)
                    .cornerRadius(16)
                }
                .padding(18)
            }
            .scrollDismissesKeyboard(.interactively)
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("가드 / 관리자 모드")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
            .onAppear {
                FirebaseSyncService.shared.fetchGuardAccountsOnce {}
            }
        }
    }

    private func handleStaffLogin() {
        let trimmedId = staffId.trimmingCharacters(in: .whitespacesAndNewlines)
        let trimmedPw = staffPw.trimmingCharacters(in: .whitespacesAndNewlines)
        staffError = ""

        if let adminName = AuthSecurityHelper.verifyAdmin(id: trimmedId, password: trimmedPw) {
            FirebaseSyncService.shared.signInStaffEmail("\(trimmedId)@baldong.com", password: trimmedPw) { _ in
                DispatchQueue.main.async {
                    self.dismiss()
                    self.store.completeAdminLogin(adminName: adminName)
                    self.store.showToast("👑 총괄 대표 관리자 (\(adminName)) 로그인 완료!")
                }
            }
            return
        }

        if let guardProf = AuthSecurityHelper.verifyGuard(id: trimmedId, password: trimmedPw) {
            FirebaseSyncService.shared.signInStaffEmail("\(trimmedId)@baldong.com", password: trimmedPw) { _ in
                DispatchQueue.main.async {
                    self.dismiss()
                    self.store.completeGuardLogin(guardProfile: guardProf)
                    self.store.showToast("👨‍✈️ 담당 가드(\(guardProf.name)) 인증 완료!")
                }
            }
            return
        }

        FirebaseSyncService.shared.fetchGuardAccountsOnce {
            DispatchQueue.main.async {
                if let guardProf = AuthSecurityHelper.verifyGuard(id: trimmedId, password: trimmedPw) {
                    FirebaseSyncService.shared.signInStaffEmail("\(guardProf.id)@baldong.com", password: trimmedPw) { _ in
                        DispatchQueue.main.async {
                            self.dismiss()
                            self.store.completeGuardLogin(guardProfile: guardProf)
                            self.store.showToast("👨‍✈️ 담당 가드(\(guardProf.name)) 인증 완료!")
                        }
                    }
                } else {
                    self.staffError = "❌ 아이디 또는 비밀번호가 일치하지 않습니다."
                }
            }
        }
    }
}
