import SwiftUI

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

// MARK: - 3. 로그인 화면 (Android LoginScreen.kt 100% 동일 + 로고 5회 터치 시 가드/관리자 모드 개방)
struct LoginView: View {
    @EnvironmentObject private var store: BaldongAppStore
    @State private var logoTapCount: Int = 0
    @State private var isStaffModeUnlocked: Bool = false

    @State private var memberEmail: String = ""
    @State private var memberName: String = ""
    @State private var isAuthProcessing: Bool = false
    @State private var memberError: String = ""

    @State private var staffId: String = ""
    @State private var staffPw: String = ""
    @State private var staffError: String = ""

    var body: some View {
        ScrollViewReader { scrollProxy in
            ScrollView {
                VStack(spacing: 16) {
                    Spacer(minLength: 36)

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
                        BaldongLogoView(size: 90)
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
                .padding(.bottom, 16)

                // 1. 일반 회원 로그인 카드
                VStack(spacing: 12) {
                    Text("회원 로그인")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundColor(BaldongTheme.textPrimary)
                    Text("안드로이드에서 가입한 이메일(Google/카카오) 또는 보호자 정보로 바로 이어서 이용하세요.")
                        .font(.system(size: 12))
                        .foregroundColor(.gray)
                        .multilineTextAlignment(.center)

                    TextField("이메일 또는 아이디 (예: example@gmail.com)", text: $memberEmail)
                        .keyboardType(.emailAddress)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                        .padding(12)
                        .background(BaldongTheme.softCardBg)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))

                    TextField("보호자 성함 (신규/간편 시작 시)", text: $memberName)
                        .padding(12)
                        .background(BaldongTheme.softCardBg)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))

                    if !memberError.isEmpty {
                        Text(memberError)
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.accentRed)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }

                    Button(action: handleEmailLogin) {
                        HStack(spacing: 8) {
                            if isAuthProcessing {
                                ProgressView().tint(.white)
                                Text("회원 정보 확인 중...")
                            } else {
                                Text("🔴")
                                Text("Google / 회원 이메일로 로그인")
                            }
                        }
                        .font(.system(size: 14, weight: .bold))
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .frame(height: 46)
                        .background(BaldongTheme.accentSky)
                        .cornerRadius(12)
                    }
                    .disabled(isAuthProcessing)

                    Button(action: handleQuickStart) {
                        HStack(spacing: 8) {
                            Text("💬")
                            Text("카카오 / 보호자 간편 바로 시작하기")
                        }
                        .font(.system(size: 13.5, weight: .bold))
                        .foregroundColor(Color(hex: 0x191919))
                        .frame(maxWidth: .infinity)
                        .frame(height: 46)
                        .background(Color(hex: 0xFEE500))
                        .cornerRadius(12)
                    }

                    Divider().padding(.vertical, 2)

                    HStack(spacing: 6) {
                        Text("아직 회원이 아니신가요?")
                            .font(.system(size: 12))
                            .foregroundColor(.gray)
                        Button(action: { store.currentScreen = .signUp }) {
                            Text("1초 간편 회원가입")
                                .font(.system(size: 13, weight: .bold))
                                .foregroundColor(BaldongTheme.accentSky)
                        }
                    }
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

                            TextField("아이디 (예: guard1 / driver / k7turbo)", text: $staffId)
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

                Spacer(minLength: 24)
            }
            .padding(.horizontal, 24)
        }
        }
        .background(BaldongTheme.background.ignoresSafeArea())
        .onAppear {
            if !store.profile.userEmail.isEmpty { memberEmail = store.profile.userEmail }
            if !store.profile.ownerName.isEmpty { memberName = store.profile.ownerName }
            FirebaseSyncService.shared.fetchGuardAccountsOnce {}
        }
    }

    private func handleEmailLogin() {
        let trimmedEmail = memberEmail.trimmingCharacters(in: .whitespacesAndNewlines)
        let trimmedName = memberName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmedEmail.isEmpty else {
            memberError = "이메일 또는 아이디를 입력해 주세요."
            return
        }
        memberError = ""
        isAuthProcessing = true

        if store.isCloudConnected {
            FirebaseSyncService.shared.checkUserExists(userId: trimmedEmail) { exists, data in
                DispatchQueue.main.async {
                    self.isAuthProcessing = false
                    if exists, let d = data {
                        let name = (d["ownerRealName"] as? String)
                            ?? (d["name"] as? String)
                            ?? (trimmedName.isEmpty ? trimmedEmail.components(separatedBy: "@").first ?? "발자국보호자" : trimmedName)
                        let phone = (d["phone"] as? String) ?? self.store.profile.ownerPhone
                        let addr = (d["address"] as? String) ?? self.store.profile.pickupAddress
                        let detail = (d["detailAddress"] as? String) ?? self.store.profile.detailAddress
                        let pts = (d["points"] as? Int) ?? (d["points"] as? NSNumber)?.intValue
                        self.store.completeMemberLogin(
                            userId: trimmedEmail,
                            email: trimmedEmail,
                            ownerName: name,
                            phone: phone,
                            address: addr,
                            detailAddress: detail,
                            provider: (d["provider"] as? String) ?? "iOS",
                            points: pts
                        )
                        self.store.showToast("🎉 \(name) 보호자님, 환영합니다!")
                    } else {
                        let fallbackName = trimmedName.isEmpty ? (trimmedEmail.components(separatedBy: "@").first ?? "발자국보호자") : trimmedName
                        self.store.completeMemberLogin(
                            userId: trimmedEmail,
                            email: trimmedEmail,
                            ownerName: fallbackName,
                            phone: self.store.profile.ownerPhone,
                            address: self.store.profile.pickupAddress,
                            detailAddress: self.store.profile.detailAddress,
                            provider: "iOS",
                            points: self.store.profile.points
                        )
                        self.store.showToast("🎉 \(fallbackName) 보호자님, 환영합니다!")
                    }
                }
            }
        } else {
            isAuthProcessing = false
            let fallbackName = trimmedName.isEmpty ? (trimmedEmail.components(separatedBy: "@").first ?? "발자국보호자") : trimmedName
            store.completeMemberLogin(
                userId: trimmedEmail,
                email: trimmedEmail,
                ownerName: fallbackName,
                phone: store.profile.ownerPhone,
                address: store.profile.pickupAddress,
                detailAddress: store.profile.detailAddress,
                provider: "iOS"
            )
            store.showToast("🎉 \(fallbackName) 보호자님, 환영합니다!")
        }
    }

    private func handleQuickStart() {
        let name = memberName.trimmingCharacters(in: .whitespacesAndNewlines)
        let resolvedName = name.isEmpty ? (store.profile.ownerName.isEmpty ? "발자국동행보호자" : store.profile.ownerName) : name
        let uid = store.profile.userId.isEmpty ? "ios_user_\(Int(Date().timeIntervalSince1970))" : store.profile.userId
        store.completeMemberLogin(
            userId: uid,
            email: memberEmail.trimmingCharacters(in: .whitespacesAndNewlines),
            ownerName: resolvedName,
            phone: store.profile.ownerPhone,
            address: store.profile.pickupAddress,
            detailAddress: store.profile.detailAddress,
            provider: "iOS"
        )
        store.showToast("🎉 \(resolvedName) 보호자님, 환영합니다!")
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
                    self.store.completeGuardLogin(guardProfile: guardProf)
                    self.store.showToast("👨‍✈️ 담당 가드(\(guardProf.name)) 인증 완료!")
                } else {
                    self.staffError = "❌ 아이디 또는 비밀번호가 일치하지 않습니다."
                }
            }
        }
    }
}

// MARK: - 4. 1초 간편 회원가입 화면 (Android SignUpScreen.kt 100% 동일)
struct SignUpView: View {
    @EnvironmentObject private var store: BaldongAppStore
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
                    .padding(.top, 12)

                    VStack(alignment: .leading, spacing: 12) {
                        fieldLabel("보호자 실명 (필수)")
                        TextField("예: 홍길동", text: $ownerName)
                            .textFieldStyle(.roundedBorder)

                        fieldLabel("이메일 계정 (필수 · 안드로이드/웹 동일 연동)")
                        TextField("예: example@gmail.com", text: $email)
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
                            Text("🎁 가입 완료 및 1,000P 받기")
                                .font(.system(size: 15, weight: .bold))
                                .foregroundColor(.white)
                                .frame(maxWidth: .infinity)
                                .frame(height: 50)
                                .background(BaldongTheme.accentSky)
                                .cornerRadius(12)
                        }
                        .padding(.top, 6)
                    }
                    .baldongCard()
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("회원가입")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("← 로그인") { store.currentScreen = .login }
                }
            }
            .sheet(isPresented: $showAddressSearch) {
                KakaoAddressSearchSheet { zip, road in
                    address = zip.isEmpty ? road : "[\(zip)] \(road)"
                }
            }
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
        guard !cleanName.isEmpty else { errorMsg = "보호자 실명을 입력해 주세요."; return }
        guard !cleanEmail.isEmpty else { errorMsg = "이메일 계정을 입력해 주세요."; return }
        guard !cleanPhone.isEmpty else { errorMsg = "휴대폰 번호를 입력해 주세요."; return }

        store.completeMemberLogin(
            userId: cleanEmail,
            email: cleanEmail,
            ownerName: cleanName,
            phone: cleanPhone,
            address: address.trimmingCharacters(in: .whitespacesAndNewlines),
            detailAddress: detailAddress.trimmingCharacters(in: .whitespacesAndNewlines),
            provider: "iOS",
            points: 1000
        )
        store.showToast("🎉 회원가입 및 웰컴 1,000P 적립 완료!")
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

                    TextField("아이디 (예: guard1 / driver / k7turbo)", text: $staffId)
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

                Spacer()
            }
            .padding(18)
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
                    self.dismiss()
                    self.store.completeGuardLogin(guardProfile: guardProf)
                    self.store.showToast("👨‍✈️ 담당 가드(\(guardProf.name)) 인증 완료!")
                } else {
                    self.staffError = "❌ 아이디 또는 비밀번호가 일치하지 않습니다."
                }
            }
        }
    }
}
