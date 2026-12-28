import SwiftUI
import AuthenticationServices
import CryptoKit
import UIKit
#if canImport(KakaoSDKCommon)
import KakaoSDKCommon
#endif
#if canImport(KakaoSDKAuth)
import KakaoSDKAuth
#endif
#if canImport(KakaoSDKUser)
import KakaoSDKUser
#endif
#if canImport(GoogleSignIn)
import GoogleSignIn
#endif
#if canImport(FirebaseCore)
import FirebaseCore
#endif

// MARK: - 소셜 인증 공통 검증 헬퍼 (가입 수단 불일치 차단 & 홍길동 필터 — Android 1:1)
private enum SocialAuthProviderHelper {
    static func displayLabel(for provider: String) -> String {
        switch provider.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() {
        case "apple": return "Apple"
        case "kakao": return "카카오"
        case "google": return "Google"
        default:
            let trimmed = provider.trimmingCharacters(in: .whitespacesAndNewlines)
            return trimmed.isEmpty ? "소셜" : trimmed
        }
    }

    static func isProviderMismatch(existingProvider: String, attemptedProvider: String) -> Bool {
        let existing = existingProvider.trimmingCharacters(in: .whitespacesAndNewlines)
        let attempted = attemptedProvider.trimmingCharacters(in: .whitespacesAndNewlines)
        if existing.isEmpty || existing.caseInsensitiveCompare("iOS") == .orderedSame {
            return false
        }
        return existing.caseInsensitiveCompare(attempted) != .orderedSame
    }

    static func sanitizedOwnerName(_ candidates: [String], fallback: String = "발자국보호자") -> String {
        for candidate in candidates {
            let trimmed = candidate.trimmingCharacters(in: .whitespacesAndNewlines)
            if !trimmed.isEmpty && trimmed != "홍길동" {
                return trimmed
            }
        }
        return fallback
    }
}

// MARK: - 카카오 공식 OAuth 인증 헬퍼 (KakaoSDKCommon / Auth / User — Android UserApiClient 1:1)
private struct KakaoAuthAccount {
    let userId: String
    let email: String
    let nickname: String
}

private enum KakaoAuthFailure: Error {
    case cancelled
    case misconfigured(String)
    case failed(String)
}

private enum KakaoSignInHelper {
    static func authenticate(completion: @escaping (Result<KakaoAuthAccount, KakaoAuthFailure>) -> Void) {
        #if canImport(KakaoSDKCommon) && canImport(KakaoSDKAuth) && canImport(KakaoSDKUser)
        func isUserCancelled(_ error: Error) -> Bool {
            guard let sdkError = error as? SdkError else { return false }
            switch sdkError {
            case .ClientFailed(let reason, _) where reason == .Cancelled:
                return true
            case .AuthFailed(let reason, _) where reason == .AccessDenied:
                return true
            default:
                return false
            }
        }

        func classifyError(_ error: Error) -> KakaoAuthFailure {
            if isUserCancelled(error) {
                return .cancelled
            }
            let raw = "\(error)".lowercased()
            if raw.contains("misconfigured") || raw.contains("invalid_client") || raw.contains("not_registered") || raw.contains("bundle") {
                return .misconfigured("⚠️ 카카오 디벨로퍼스 콘솔에서 iOS 플랫폼(번들 ID: com.baldong.app) 설정을 확인해 주세요.")
            }
            if let sdkError = error as? SdkError {
                switch sdkError {
                case .AuthFailed(let reason, let info):
                    let detail = info?.errorDescription ?? "\(reason)"
                    return .failed("카카오 인증에 실패했습니다: \(detail)")
                case .ApiFailed(let reason, let info):
                    let detail = info?.msg ?? "\(reason)"
                    return .failed("카카오 계정 정보를 불러오지 못했습니다: \(detail)")
                case .ClientFailed(let reason, let message):
                    let detail = message ?? "\(reason)"
                    return .failed("카카오 로그인 실패: \(detail)")
                default:
                    return .failed("카카오 로그인에 실패했습니다. 다시 시도해 주세요.")
                }
            }
            return .failed("카카오 로그인 중 오류가 발생했습니다. 네트워크 확인 후 다시 시도해 주세요.")
        }

        func fetchKakaoProfile() {
            UserApi.shared.me { user, meError in
                if let meError = meError {
                    DispatchQueue.main.async {
                        completion(.failure(classifyError(meError)))
                    }
                    return
                }
                guard let user = user else {
                    DispatchQueue.main.async {
                        completion(.failure(.failed("카카오 계정 정보를 불러오지 못했습니다. 다시 시도해 주세요.")))
                    }
                    return
                }
                let rawNick = (user.kakaoAccount?.profile?.nickname ?? user.properties?["nickname"] ?? "")
                    .trimmingCharacters(in: .whitespacesAndNewlines)
                let cleanNick = (rawNick.isEmpty || rawNick == "홍길동") ? "" : rawNick
                let rawEmail = (user.kakaoAccount?.email ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                let resolvedEmail: String
                if !rawEmail.isEmpty {
                    resolvedEmail = rawEmail
                } else if let kakaoId = user.id {
                    resolvedEmail = "kakao_\(kakaoId)@kakao.com"
                } else {
                    DispatchQueue.main.async {
                        completion(.failure(.failed("카카오 고유 식별자를 확인하지 못했습니다. 다시 시도해 주세요.")))
                    }
                    return
                }
                DispatchQueue.main.async {
                    completion(.success(KakaoAuthAccount(
                        userId: resolvedEmail,
                        email: resolvedEmail,
                        nickname: cleanNick
                    )))
                }
            }
        }

        func loginWithKakaoWebAccount() {
            UserApi.shared.loginWithKakaoAccount { oauthToken, error in
                if let error = error {
                    DispatchQueue.main.async {
                        completion(.failure(classifyError(error)))
                    }
                    return
                }
                if oauthToken != nil {
                    fetchKakaoProfile()
                } else {
                    DispatchQueue.main.async {
                        completion(.failure(.failed("카카오 인증 토큰을 받지 못했습니다. 다시 시도해 주세요.")))
                    }
                }
            }
        }

        DispatchQueue.main.async {
            UserApi.shared.loginWithKakaoTalk { oauthToken, error in
                if let error = error {
                    if isUserCancelled(error) {
                        DispatchQueue.main.async {
                            completion(.failure(.cancelled))
                        }
                        return
                    }
                    // 카카오톡 앱 미설치 또는 인증 불가 시 카카오계정 웹 로그인으로 안전 전환 (KakaoSDK 권장 패턴 & Android 1:1)
                    loginWithKakaoWebAccount()
                } else if oauthToken != nil {
                    fetchKakaoProfile()
                } else {
                    loginWithKakaoWebAccount()
                }
            }
        }
        #else
        DispatchQueue.main.async {
            completion(.failure(.misconfigured("⚠️ 카카오 iOS SDK가 프로젝트에 연결되지 않았습니다. 빌드 설정을 확인해 주세요.")))
        }
        #endif
    }
}

// MARK: - Google 공식 OAuth 인증 헬퍼 (GoogleSignIn-iOS — Android Google 계정 100% 동일 연동)
private struct GoogleAuthAccount {
    let userId: String
    let email: String
    let nickname: String
    let idToken: String
    let accessToken: String
}

private enum GoogleAuthFailure: Error {
    case cancelled
    case failed(String)
}

private enum GoogleSignInHelper {
    private static let fallbackIosClientId = "797590460763-vmt8gat08h3ak7m6blsb3796c8hs8m9p.apps.googleusercontent.com"

    private static func topPresentingViewController() -> UIViewController? {
        let scenes = UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
        let keyWindow = scenes
            .first(where: { $0.activationState == .foregroundActive })?
            .windows.first(where: { $0.isKeyWindow })
            ?? scenes.flatMap(\.windows).first(where: { $0.isKeyWindow })
            ?? scenes.flatMap(\.windows).first
        var top = keyWindow?.rootViewController
        while let presented = top?.presentedViewController {
            top = presented
        }
        return top
    }

    static func authenticate(completion: @escaping (Result<GoogleAuthAccount, GoogleAuthFailure>) -> Void) {
        #if canImport(GoogleSignIn)
        DispatchQueue.main.async {
            guard let presenter = topPresentingViewController() else {
                completion(.failure(.failed("Google 로그인 화면을 열 수 없습니다. 다시 시도해 주세요.")))
                return
            }

            var resolvedClientId = fallbackIosClientId
            #if canImport(FirebaseCore)
            if let firebaseClientId = FirebaseApp.app()?.options.clientID, !firebaseClientId.isEmpty {
                resolvedClientId = firebaseClientId
            }
            #endif
            GIDSignIn.sharedInstance.configuration = GIDConfiguration(clientID: resolvedClientId)

            GIDSignIn.sharedInstance.signIn(withPresenting: presenter) { signInResult, error in
                if let error = error {
                    let nsErr = error as NSError
                    if nsErr.domain == kGIDSignInErrorDomain && nsErr.code == GIDSignInError.canceled.rawValue {
                        DispatchQueue.main.async {
                            completion(.failure(.cancelled))
                        }
                        return
                    }
                    DispatchQueue.main.async {
                        completion(.failure(.failed("Google 로그인에 실패했습니다: \(error.localizedDescription)")))
                    }
                    return
                }
                guard let result = signInResult else {
                    DispatchQueue.main.async {
                        completion(.failure(.failed("Google 계정 정보를 불러오지 못했습니다.")))
                    }
                    return
                }
                let user = result.user
                let email = (user.profile?.email ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                guard !email.isEmpty else {
                    DispatchQueue.main.async {
                        completion(.failure(.failed("Google 계정 이메일 정보를 불러오지 못했습니다.")))
                    }
                    return
                }
                let rawName = (user.profile?.name ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                let fallbackPrefix = email.components(separatedBy: "@").first ?? ""
                let cleanName = SocialAuthProviderHelper.sanitizedOwnerName([rawName, fallbackPrefix], fallback: "")
                let idToken = user.idToken?.tokenString ?? ""
                let accessToken = user.accessToken.tokenString
                DispatchQueue.main.async {
                    completion(.success(GoogleAuthAccount(
                        userId: email,
                        email: email,
                        nickname: cleanName,
                        idToken: idToken,
                        accessToken: accessToken
                    )))
                }
            }
        }
        #else
        DispatchQueue.main.async {
            completion(.failure(.failed("⚠️ GoogleSignIn iOS SDK가 프로젝트에 연결되지 않았습니다. 빌드 설정을 확인해 주세요.")))
        }
        #endif
    }
}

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
    @State private var unregisteredAccount: SocialAuthPrefill? = nil
    @State private var showUnregisteredAlert: Bool = false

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

                    // 1. iOS 회원 로그인 카드 (Google + 카카오 + Apple 3종 공식 OAuth)
                    VStack(spacing: 12) {
                        Text("회원 로그인")
                            .font(.system(size: 16.5, weight: .bold))
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text("Google, 카카오톡 또는 Apple 계정으로 간편하게 시작하세요.")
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

                        // 1) 🔴 Google 계정으로 로그인 (공식 GoogleSignIn SDK — Android Google 계정 100% 동일 연동)
                        Button(action: handleGoogleLogin) {
                            HStack(spacing: 8) {
                                Text("🔴")
                                    .font(.system(size: 15))
                                Text("Google 계정으로 로그인")
                                    .font(.system(size: 15, weight: .bold))
                            }
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .frame(height: 50)
                            .background(BaldongTheme.accentSky)
                            .cornerRadius(12)
                        }
                        .disabled(isAuthProcessing)

                        // 2) 💬 카카오톡으로 간편 로그인 (공식 KakaoSDK OAuth — Android 1:1)
                        Button(action: handleKakaoLogin) {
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

                        // 3) 🍎 Apple로 로그인 (Apple 공식 SignInWithAppleButton)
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
        .alert("미가입 계정 안내", isPresented: $showUnregisteredAlert) {
            Button("회원가입 하러가기") {
                if let pending = unregisteredAccount {
                    store.pendingSocialSignUp = pending
                }
                unregisteredAccount = nil
                store.currentScreen = .signUp
            }
            Button("닫기", role: .cancel) {
                unregisteredAccount = nil
            }
        } message: {
            if let pending = unregisteredAccount {
                let label = SocialAuthProviderHelper.displayLabel(for: pending.provider)
                Text("가입되지 않았거나 탈퇴한 \(label) 계정입니다.\n(\(pending.email))\n간편 회원가입을 먼저 진행해 주세요.")
            } else {
                Text("가입되지 않은 계정입니다. 간편 회원가입을 먼저 진행해 주세요.")
            }
        }
    }

    // MARK: - Google 공식 OAuth 로그인
    private func handleGoogleLogin() {
        guard !isAuthProcessing else { return }
        memberError = ""
        isAuthProcessing = true
        GoogleSignInHelper.authenticate { result in
            switch result {
            case .success(let account):
                let finishLogin = {
                    self.completeSocialLogin(
                        provider: "Google",
                        userId: account.userId,
                        email: account.email,
                        displayName: account.nickname
                    )
                }
                if !account.idToken.isEmpty {
                    FirebaseSyncService.shared.signInWithGoogle(
                        idToken: account.idToken,
                        accessToken: account.accessToken
                    ) { _ in
                        DispatchQueue.main.async { finishLogin() }
                    }
                } else {
                    finishLogin()
                }
            case .failure(.cancelled):
                self.isAuthProcessing = false
                self.store.showToast("Google 로그인이 취소되었습니다.")
            case .failure(.failed(let msg)):
                self.isAuthProcessing = false
                self.memberError = msg
            }
        }
    }

    // MARK: - 카카오 공식 OAuth 로그인
    private func handleKakaoLogin() {
        guard !isAuthProcessing else { return }
        memberError = ""
        isAuthProcessing = true
        KakaoSignInHelper.authenticate { result in
            switch result {
            case .success(let account):
                self.completeSocialLogin(
                    provider: "Kakao",
                    userId: account.userId,
                    email: account.email,
                    displayName: account.nickname
                )
            case .failure(.cancelled):
                self.isAuthProcessing = false
                self.store.showToast("카카오 로그인이 취소되었습니다.")
            case .failure(.misconfigured(let msg)), .failure(.failed(let msg)):
                self.isAuthProcessing = false
                self.memberError = msg
            }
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
            let finalName = SocialAuthProviderHelper.sanitizedOwnerName([resolvedName], fallback: "Apple 보호자")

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
            // 이메일 수동 우회 로그인 차단: 유료 Apple Developer 서명 필요 안내
            memberError = "⚠️ Apple 로그인을 실행할 수 없습니다. (유료 Apple Developer 서명 후 활성화됩니다. 현재는 Google 또는 카카오톡 로그인을 이용해 주세요.)"
        }
    }

    // MARK: - 카카오 / Apple 공통 Firestore 가입 여부 및 제공자(provider) 검증 후 로그인 완료 (Android 1:1)
    private func completeSocialLogin(provider: String, userId: String, email: String, displayName: String) {
        let cleanId = userId.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanEmail = email.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanName = displayName.trimmingCharacters(in: .whitespacesAndNewlines)
        let providerLabel = SocialAuthProviderHelper.displayLabel(for: provider)

        guard store.isCloudConnected, !cleanId.isEmpty else {
            isAuthProcessing = false
            memberError = "서버 연결 확인에 실패했습니다. 네트워크 상태를 확인한 뒤 다시 시도해 주세요."
            return
        }

        isAuthProcessing = true
        FirebaseSyncService.shared.checkUserExists(
            userId: cleanId,
            email: cleanEmail,
            onError: { errMsg in
                DispatchQueue.main.async {
                    self.isAuthProcessing = false
                    self.memberError = "서버 연결 확인에 실패했습니다. 네트워크 확인 후 다시 시도해 주세요. (\(errMsg))"
                }
            }
        ) { exists, data in
            DispatchQueue.main.async {
                self.isAuthProcessing = false
                guard exists, let d = data else {
                    // 미가입 또는 탈퇴 계정 → 로그인 차단 및 회원가입 유도 (Android LoginScreen 1:1)
                    self.unregisteredAccount = SocialAuthPrefill(
                        provider: provider,
                        userId: cleanId,
                        email: cleanEmail.isEmpty ? cleanId : cleanEmail,
                        ownerName: SocialAuthProviderHelper.sanitizedOwnerName([cleanName], fallback: "")
                    )
                    self.showUnregisteredAlert = true
                    return
                }

                // 가입된 소셜 제공자(provider) 일치 검증 — 카카오/Apple 교차 로그인 혼선 차단
                let existingProvider = ((d["provider"] as? String) ?? "")
                    .trimmingCharacters(in: .whitespacesAndNewlines)
                if SocialAuthProviderHelper.isProviderMismatch(existingProvider: existingProvider, attemptedProvider: provider) {
                    let existingLabel = SocialAuthProviderHelper.displayLabel(for: existingProvider)
                    self.memberError = "⚠️ 이미 \(existingLabel) 계정으로 가입된 회원입니다. '\(existingLabel)' 로그인 버튼을 이용해 주세요."
                    self.store.showToast("⚠️ \(existingLabel) 계정으로 가입된 회원입니다.")
                    return
                }

                let resolvedDocId = ((d["userId"] as? String) ?? "")
                    .trimmingCharacters(in: .whitespacesAndNewlines)
                let finalUserId = resolvedDocId.isEmpty ? cleanId : resolvedDocId
                let prevLocalUid = self.store.profile.userId.trimmingCharacters(in: .whitespacesAndNewlines)
                let isSameLocalUser = !prevLocalUid.isEmpty && prevLocalUid.caseInsensitiveCompare(finalUserId) == .orderedSame

                let name = SocialAuthProviderHelper.sanitizedOwnerName(
                    [
                        (d["ownerRealName"] as? String) ?? "",
                        (d["name"] as? String) ?? "",
                        cleanName
                    ],
                    fallback: "발자국보호자"
                )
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
                let resolvedEmail = cleanEmail.isEmpty
                    ? (((d["email"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? finalUserId : ((d["email"] as? String) ?? finalUserId))
                    : cleanEmail

                self.store.completeMemberLogin(
                    userId: finalUserId,
                    email: resolvedEmail,
                    ownerName: name,
                    phone: phone,
                    address: addr,
                    detailAddress: detail,
                    provider: existingProvider.isEmpty ? provider : existingProvider,
                    points: pts,
                    lastRouletteDate: lastRoulette,
                    referralRedeemed: referralRedeemed,
                    storeReviewClaimed: storeReviewClaimed
                )
                self.store.showToast("🎉 [\(providerLabel)] \(name) 보호자님, 환영합니다!")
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

// MARK: - 4. iOS 1초 간편 회원가입 화면 (카카오 공식 OAuth + Apple 공식 Sign-In 본인 인증 필수)
struct SignUpView: View {
    @EnvironmentObject private var store: BaldongAppStore
    @State private var selectedProvider: String = "" // "Kakao" or "Apple"
    @State private var socialUserId: String = ""
    @State private var isSocialVerified: Bool = false
    @State private var isAuthProcessing: Bool = false
    @State private var currentAppleNonce: String = ""
    @State private var ownerName: String = ""
    @State private var email: String = ""
    @State private var phone: String = ""
    @State private var address: String = ""
    @State private var detailAddress: String = ""
    @State private var showAddressSearch: Bool = false
    @State private var errorMsg: String = ""

    private var verifiedProviderLabel: String {
        SocialAuthProviderHelper.displayLabel(for: selectedProvider)
    }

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

                    // 1. 소셜 계정 실제 OAuth 인증 카드 (카카오 / Apple 2종)
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            Text("1단계 · 소셜 계정 인증 (필수)")
                                .font(.system(size: 13.5, weight: .bold))
                                .foregroundColor(BaldongTheme.textPrimary)
                            Spacer()
                            if isSocialVerified {
                                Text("✅ \(verifiedProviderLabel) 인증 완료")
                                    .font(.system(size: 11, weight: .bold))
                                    .foregroundColor(BaldongTheme.accentGreen)
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 3)
                                    .background(BaldongTheme.softGreenBg)
                                    .cornerRadius(6)
                            } else {
                                Text("인증 필요")
                                    .font(.system(size: 11, weight: .bold))
                                    .foregroundColor(BaldongTheme.accentOrange)
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 3)
                                    .background(BaldongTheme.softOrangeBg)
                                    .cornerRadius(6)
                            }
                        }

                        if isAuthProcessing {
                            HStack(spacing: 8) {
                                ProgressView()
                                Text("소셜 계정 인증을 진행하는 중...")
                                    .font(.system(size: 12.5, weight: .semibold))
                                    .foregroundColor(BaldongTheme.textSecondary)
                            }
                            .padding(.vertical, 4)
                        }

                        // Google 공식 OAuth 회원가입 인증 버튼 (Android Google 가입 1:1 동일 연동)
                        Button(action: handleGoogleSignUp) {
                            HStack(spacing: 6) {
                                Text("🔴")
                                Text("Google 계정으로 간편 회원가입 인증")
                                    .font(.system(size: 14, weight: .bold))
                            }
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .frame(height: 46)
                            .background(BaldongTheme.accentSky)
                            .cornerRadius(11)
                            .overlay(
                                RoundedRectangle(cornerRadius: 11)
                                    .stroke(isSocialVerified && selectedProvider == "Google" ? BaldongTheme.textPrimary : Color.clear, lineWidth: 2)
                            )
                        }
                        .buttonStyle(.plain)
                        .disabled(isAuthProcessing)

                        // 카카오 공식 OAuth 회원가입 인증 버튼
                        Button(action: handleKakaoSignUp) {
                            HStack(spacing: 6) {
                                Text("💬")
                                Text("카카오로 간편 회원가입 인증")
                                    .font(.system(size: 14, weight: .bold))
                            }
                            .foregroundColor(Color(hex: 0x191919))
                            .frame(maxWidth: .infinity)
                            .frame(height: 46)
                            .background(Color(hex: 0xFEE500))
                            .cornerRadius(11)
                            .overlay(
                                RoundedRectangle(cornerRadius: 11)
                                    .stroke(isSocialVerified && selectedProvider == "Kakao" ? Color(hex: 0x191919) : Color.clear, lineWidth: 2)
                            )
                        }
                        .buttonStyle(.plain)
                        .disabled(isAuthProcessing)

                        // Apple 공식 회원가입 인증 버튼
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
                                .stroke(isSocialVerified && selectedProvider == "Apple" ? BaldongTheme.accentSky : Color.clear, lineWidth: 2)
                        )
                        .disabled(isAuthProcessing)

                        if isSocialVerified {
                            HStack(spacing: 6) {
                                Image(systemName: "checkmark.seal.fill")
                                    .foregroundColor(BaldongTheme.accentGreen)
                                Text("인증된 \(verifiedProviderLabel) 계정: \(email.isEmpty ? socialUserId : email)")
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundColor(BaldongTheme.textPrimary)
                                    .lineLimit(1)
                            }
                            .padding(10)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(BaldongTheme.softGreenBg)
                            .cornerRadius(8)
                        }
                    }
                    .baldongCard()

                    // 2. 보호자 기본 정보 입력 카드
                    VStack(alignment: .leading, spacing: 12) {
                        Text("2단계 · 보호자 기본 정보")
                            .font(.system(size: 13.5, weight: .bold))
                            .foregroundColor(BaldongTheme.textPrimary)

                        fieldLabel("보호자 실명 (필수)")
                        TextField("보호자 성함 입력", text: $ownerName)
                            .textFieldStyle(.roundedBorder)

                        fieldLabel("인증된 소셜 계정 이메일 (자동 연동)")
                        HStack {
                            Text(isSocialVerified ? (email.isEmpty ? socialUserId : email) : "위에서 Google, 카카오 또는 Apple 계정 인증을 먼저 진행해 주세요.")
                                .font(.system(size: 13, weight: isSocialVerified ? .semibold : .regular))
                                .foregroundColor(isSocialVerified ? BaldongTheme.textPrimary : .gray)
                                .lineLimit(1)
                            Spacer()
                            if isSocialVerified {
                                Image(systemName: "lock.fill")
                                    .font(.caption)
                                    .foregroundColor(BaldongTheme.accentGreen)
                            }
                        }
                        .padding(10)
                        .background(BaldongTheme.softCardBg)
                        .cornerRadius(8)
                        .overlay(
                            RoundedRectangle(cornerRadius: 8)
                                .stroke(isSocialVerified ? BaldongTheme.accentGreen.opacity(0.4) : BaldongTheme.softSlateBorder, lineWidth: 1)
                        )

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
                            Text(
                                !isSocialVerified
                                    ? "소셜 인증 후 가입 완료하기"
                                    : (selectedProvider == "Apple"
                                        ? "🍎 Apple 가입 완료 및 1,000P 받기"
                                        : (selectedProvider == "Google"
                                            ? "🔴 Google 가입 완료 및 1,000P 받기"
                                            : "💬 카카오 가입 완료 및 1,000P 받기"))
                            )
                            .font(.system(size: 15, weight: .bold))
                            .foregroundColor(
                                !isSocialVerified
                                    ? .white
                                    : (selectedProvider == "Kakao" ? Color(hex: 0x191919) : .white)
                            )
                            .frame(maxWidth: .infinity)
                            .frame(height: 50)
                            .background(
                                !isSocialVerified
                                    ? Color.gray.opacity(0.45)
                                    : (selectedProvider == "Apple"
                                        ? Color.black
                                        : (selectedProvider == "Google"
                                            ? BaldongTheme.accentSky
                                            : Color(hex: 0xFEE500)))
                            )
                            .cornerRadius(12)
                        }
                        .disabled(!isSocialVerified || isAuthProcessing)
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
                if let pre = store.pendingSocialSignUp, !pre.userId.isEmpty {
                    selectedProvider = pre.provider
                    socialUserId = pre.userId
                    email = pre.email.isEmpty ? pre.userId : pre.email
                    let cleanPreName = SocialAuthProviderHelper.sanitizedOwnerName([pre.ownerName], fallback: "")
                    if !cleanPreName.isEmpty { ownerName = cleanPreName }
                    isSocialVerified = true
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

    private func handleGoogleSignUp() {
        guard !isAuthProcessing else { return }
        errorMsg = ""
        isAuthProcessing = true
        GoogleSignInHelper.authenticate { result in
            self.isAuthProcessing = false
            switch result {
            case .success(let account):
                self.selectedProvider = "Google"
                self.socialUserId = account.userId
                self.email = account.email
                if !account.nickname.isEmpty && self.ownerName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    self.ownerName = account.nickname
                }
                self.isSocialVerified = true
                self.errorMsg = ""
                if !account.idToken.isEmpty {
                    FirebaseSyncService.shared.signInWithGoogle(
                        idToken: account.idToken,
                        accessToken: account.accessToken
                    ) { _ in }
                }
                self.store.showToast("✅ Google 계정이 인증되었습니다! 아래 정보를 입력해 가입을 완료해 주세요.")
            case .failure(.cancelled):
                self.store.showToast("Google 회원가입 인증이 취소되었습니다.")
            case .failure(.failed(let msg)):
                self.errorMsg = msg
            }
        }
    }

    private func handleKakaoSignUp() {
        guard !isAuthProcessing else { return }
        errorMsg = ""
        isAuthProcessing = true
        KakaoSignInHelper.authenticate { result in
            self.isAuthProcessing = false
            switch result {
            case .success(let account):
                self.selectedProvider = "Kakao"
                self.socialUserId = account.userId
                self.email = account.email
                if !account.nickname.isEmpty && self.ownerName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    self.ownerName = account.nickname
                }
                self.isSocialVerified = true
                self.errorMsg = ""
                self.store.showToast("✅ 카카오 계정이 인증되었습니다! 아래 정보를 입력해 가입을 완료해 주세요.")
            case .failure(.cancelled):
                self.store.showToast("카카오 회원가입 인증이 취소되었습니다.")
            case .failure(.misconfigured(let msg)), .failure(.failed(let msg)):
                self.errorMsg = msg
            }
        }
    }

    private func handleAppleSignUpResult(_ result: Result<ASAuthorization, Error>) {
        errorMsg = ""
        switch result {
        case .success(let auth):
            guard let credential = auth.credential as? ASAuthorizationAppleIDCredential else {
                errorMsg = "Apple 인증 정보를 불러오지 못했습니다."
                return
            }
            let uid = credential.user
            let given = credential.fullName?.givenName ?? ""
            let family = credential.fullName?.familyName ?? ""
            let combinedName = "\(family)\(given)".trimmingCharacters(in: .whitespacesAndNewlines)

            let resolvedEmail = (credential.email?.isEmpty == false)
                ? (credential.email ?? "")
                : AppleSignInHelper.cachedEmail(userId: uid)
            let resolvedName = SocialAuthProviderHelper.sanitizedOwnerName(
                [combinedName, AppleSignInHelper.cachedName(userId: uid)],
                fallback: ""
            )

            AppleSignInHelper.cacheAppleProfile(userId: uid, email: resolvedEmail, name: resolvedName)
            selectedProvider = "Apple"
            socialUserId = resolvedEmail.isEmpty ? "apple_\(uid)" : resolvedEmail
            email = resolvedEmail.isEmpty ? socialUserId : resolvedEmail
            if !resolvedName.isEmpty && ownerName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                ownerName = resolvedName
            }
            isSocialVerified = true

            if let tokenData = credential.identityToken,
               let idToken = String(data: tokenData, encoding: .utf8),
               !currentAppleNonce.isEmpty {
                FirebaseSyncService.shared.signInWithApple(idToken: idToken, rawNonce: currentAppleNonce) { _ in }
            }
            store.showToast("✅ Apple 계정이 인증되었습니다! 아래 정보를 입력해 가입을 완료해 주세요.")

        case .failure(let error):
            let nsErr = error as NSError
            if nsErr.domain == ASAuthorizationError.errorDomain && nsErr.code == ASAuthorizationError.canceled.rawValue {
                return
            }
            errorMsg = "⚠️ Apple 회원가입을 실행할 수 없습니다. (유료 Apple Developer 서명 후 활성화됩니다. 현재는 Google 또는 카카오톡 간편 회원가입을 이용해 주세요.)"
        }
    }

    private func fieldLabel(_ text: String) -> some View {
        Text(text)
            .font(.system(size: 12, weight: .bold))
            .foregroundColor(BaldongTheme.textBody)
    }

    private func submitSignUp() {
        guard isSocialVerified, !socialUserId.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty, !selectedProvider.isEmpty else {
            errorMsg = "먼저 위에서 카카오 또는 Apple 계정 인증을 완료해 주세요."
            return
        }
        let cleanName = ownerName.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanEmail = email.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanPhone = phone.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanAddr = address.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanDetail = detailAddress.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanName.isEmpty && cleanName != "홍길동" else {
            errorMsg = "보호자 실명을 정확히 입력해 주세요."
            return
        }
        guard !cleanPhone.isEmpty else {
            errorMsg = "휴대폰 번호를 입력해 주세요."
            return
        }
        guard store.isCloudConnected else {
            errorMsg = "서버에 연결되어 있지 않습니다. 네트워크를 확인한 뒤 다시 시도해 주세요."
            return
        }
        errorMsg = ""
        isAuthProcessing = true

        let finalUid = socialUserId.trimmingCharacters(in: .whitespacesAndNewlines)
        let providerLabel = SocialAuthProviderHelper.displayLabel(for: selectedProvider)
        let providerValue = selectedProvider

        FirebaseSyncService.shared.checkUserExists(
            userId: finalUid,
            email: cleanEmail,
            onError: { errMsg in
                DispatchQueue.main.async {
                    self.isAuthProcessing = false
                    self.errorMsg = "서버 확인에 실패했습니다. 네트워크 확인 후 다시 시도해 주세요. (\(errMsg))"
                }
            }
        ) { exists, data in
            DispatchQueue.main.async {
                self.isAuthProcessing = false
                if exists, let d = data {
                    let existingProvider = ((d["provider"] as? String) ?? "")
                        .trimmingCharacters(in: .whitespacesAndNewlines)
                    if SocialAuthProviderHelper.isProviderMismatch(existingProvider: existingProvider, attemptedProvider: providerValue) {
                        let existingLabel = SocialAuthProviderHelper.displayLabel(for: existingProvider)
                        self.errorMsg = "⚠️ 이미 \(existingLabel) 계정으로 가입된 이메일입니다. 로그인 화면에서 '\(existingLabel)' 로그인을 이용해 주세요."
                        return
                    }
                    let existingDocId = ((d["userId"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                    let resolvedUid = existingDocId.isEmpty ? finalUid : existingDocId
                    let existingPoints = (d["points"] as? Int) ?? (d["points"] as? NSNumber)?.intValue
                    let lastRoulette = d["lastRouletteDate"] as? String
                    let referralRedeemed = d["referralRedeemed"] as? Bool
                    let storeReviewClaimed = d["storeReviewClaimed"] as? Bool
                    self.store.pendingSocialSignUp = nil
                    self.store.completeMemberLogin(
                        userId: resolvedUid,
                        email: cleanEmail.isEmpty ? resolvedUid : cleanEmail,
                        ownerName: cleanName,
                        phone: cleanPhone,
                        address: cleanAddr,
                        detailAddress: cleanDetail,
                        provider: existingProvider.isEmpty ? providerValue : existingProvider,
                        points: existingPoints,
                        lastRouletteDate: lastRoulette,
                        referralRedeemed: referralRedeemed,
                        storeReviewClaimed: storeReviewClaimed
                    )
                    self.store.showToast("🎉 [\(providerLabel)] 이미 가입된 계정입니다. 기존 정보와 포인트로 로그인했습니다!")
                } else {
                    self.store.pendingSocialSignUp = nil
                    self.store.completeMemberLogin(
                        userId: finalUid,
                        email: cleanEmail.isEmpty ? finalUid : cleanEmail,
                        ownerName: cleanName,
                        phone: cleanPhone,
                        address: cleanAddr,
                        detailAddress: cleanDetail,
                        provider: providerValue,
                        points: 1000
                    )
                    self.store.showToast("🎉 [\(providerLabel)] 회원가입 및 웰컴 1,000P 적립 완료!")
                }
            }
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
