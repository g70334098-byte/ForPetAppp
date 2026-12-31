import SwiftUI
import UIKit
import UserNotifications
#if canImport(FirebaseMessaging)
import FirebaseMessaging
#endif
#if canImport(KakaoSDKCommon)
import KakaoSDKCommon
#endif
#if canImport(KakaoSDKAuth)
import KakaoSDKAuth
#endif
#if canImport(GoogleSignIn)
import GoogleSignIn
#endif

// MARK: - iOS APNs + Firebase Cloud Messaging (FCM) 원격 푸시 & Kakao OAuth 델리게이트
final class BaldongAppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        #if canImport(KakaoSDKCommon)
        KakaoSDK.initSDK(appKey: "a1f087e3d3c32d7724ebbcc750b89649")
        #endif
        FirebaseSyncService.shared.configureIfAvailable()
        UNUserNotificationCenter.current().delegate = self
        #if canImport(FirebaseMessaging)
        if FirebaseSyncService.shared.isConfigured {
            Messaging.messaging().delegate = self
        }
        #endif
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .badge, .sound]) { granted, _ in
            guard granted else { return }
            DispatchQueue.main.async {
                UIApplication.shared.registerForRemoteNotifications()
            }
        }
        return true
    }

    func application(
        _ application: UIApplication,
        didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data
    ) {
        #if canImport(FirebaseMessaging)
        if FirebaseSyncService.shared.isConfigured {
            Messaging.messaging().apnsToken = deviceToken
            Messaging.messaging().token { token, _ in
                if let token = token, !token.isEmpty {
                    FirebaseSyncService.shared.cacheAndSyncIosFcmToken(token)
                    Messaging.messaging().subscribe(toTopic: "all_users") { _ in }
                }
            }
        }
        #endif
    }

    func application(
        _ application: UIApplication,
        didFailToRegisterForRemoteNotificationsWithError error: Error
    ) {
        // 시뮬레이터 또는 APNs 미설정 환경에서는 앱 실행에 영향 없이 무시
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        completionHandler([.banner, .badge, .sound])
    }

    func application(
        _ app: UIApplication,
        open url: URL,
        options: [UIApplication.OpenURLOptionsKey: Any] = [:]
    ) -> Bool {
        #if canImport(GoogleSignIn)
        if GIDSignIn.sharedInstance.handle(url) {
            return true
        }
        #endif
        #if canImport(KakaoSDKAuth)
        if AuthApi.isKakaoTalkLoginUrl(url) {
            return AuthController.handleOpenUrl(url: url)
        }
        #endif
        return false
    }
}

#if canImport(FirebaseMessaging)
extension BaldongAppDelegate: MessagingDelegate {
    func messaging(_ messaging: Messaging, didReceiveRegistrationToken fcmToken: String?) {
        guard let token = fcmToken, !token.isEmpty else { return }
        FirebaseSyncService.shared.cacheAndSyncIosFcmToken(token)
        messaging.subscribe(toTopic: "all_users") { _ in }
    }
}
#endif

@main
struct BaldongApp: App {
    @UIApplicationDelegateAdaptor(BaldongAppDelegate.self) private var appDelegate
    @StateObject private var store = BaldongAppStore()
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            RootRouterView()
                .environmentObject(store)
                .tint(BaldongTheme.accentSky)
                .preferredColorScheme(.light)
                .dynamicTypeSize(store.isLargeFontMode ? .xLarge : .medium)
                .onAppear {
                    // 🏥 186개 번들 병원 + Firestore 원격 병원 오프라인 캐시 즉시 적용 & 실시간 구독
                    let cachedHospitals = HospitalRepository.loadBundledWithCachedRemoteOverrides()
                    if !cachedHospitals.isEmpty {
                        store.hospitals = cachedHospitals
                    }
                    RemoteHospitalSyncService.shared.startListening { merged in
                        store.hospitals = merged
                    }
                }
                .onChange(of: scenePhase) { newPhase in
                    if newPhase == .active,
                       (store.currentScreen == .main || store.currentScreen == .driver || store.currentScreen == .admin) {
                        store.refreshRealtimeOrders(forceServerFetch: true, reattachListener: false)
                    } else if newPhase == .inactive || newPhase == .background {
                        store.flushPendingLocalSaves()
                    }
                }
                .onOpenURL { url in
                    #if canImport(GoogleSignIn)
                    if GIDSignIn.sharedInstance.handle(url) {
                        return
                    }
                    #endif
                    #if canImport(KakaoSDKAuth)
                    if AuthApi.isKakaoTalkLoginUrl(url) {
                        _ = AuthController.handleOpenUrl(url: url)
                    }
                    #endif
                }
        }
    }
}

struct RootRouterView: View {
    @EnvironmentObject private var store: BaldongAppStore

    var body: some View {
        ZStack(alignment: .bottom) {
            Group {
                switch store.currentScreen {
                case .onboarding:
                    OnboardingView()
                case .terms:
                    TermsAgreementView()
                case .login:
                    LoginView()
                case .signUp:
                    SignUpView()
                case .main:
                    MainShellView()
                case .driver:
                    GuardModeView()
                case .admin:
                    AdminDashboardView()
                }
            }

            if let toast = store.toastMessage {
                Text(toast)
                    .font(.system(size: 12.5, weight: .bold))
                    .foregroundColor(.white)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 16)
                    .padding(.vertical, 10)
                    .background(BaldongTheme.textPrimary.opacity(0.92))
                    .cornerRadius(20)
                    .shadow(radius: 6)
                    .padding(.horizontal, 20)
                    .padding(.bottom, 74)
                    .transition(.opacity)
            }

            if let update = store.forceUpdateInfo {
                ZStack {
                    Color.black.opacity(0.72).ignoresSafeArea()
                    VStack(spacing: 16) {
                        Text("🚀")
                            .font(.system(size: 44))
                        Text("필수 업데이트 안내")
                            .font(.title3.bold())
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text("최신 버전: v\(update.latestVersionName) (빌드 \(update.minVersionCode)+)")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.accentSkyDark)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 5)
                            .background(BaldongTheme.softSkyBg)
                            .cornerRadius(8)
                        Text(update.updateMessage)
                            .font(.subheadline)
                            .foregroundColor(BaldongTheme.textBody)
                            .multilineTextAlignment(.center)
                            .lineSpacing(4)
                        Button {
                            if let url = URL(string: update.storeUrl) {
                                UIApplication.shared.open(url)
                            }
                        } label: {
                            Text("지금 최신 버전 업데이트")
                                .font(.headline)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 14)
                                .background(BaldongTheme.accentSky)
                                .foregroundColor(.white)
                                .cornerRadius(12)
                        }
                    }
                    .padding(24)
                    .background(Color.white)
                    .cornerRadius(20)
                    .shadow(radius: 16)
                    .padding(.horizontal, 28)
                }
                .zIndex(999)
            }
        }
        .animation(.easeInOut(duration: 0.2), value: store.toastMessage)
    }
}

// MARK: - 메인 4탭 셸 (Android BaldongMainScreen.kt 100% 동일 레이아웃 & 웜 베이지 톤)
struct MainShellView: View {
    @EnvironmentObject private var store: BaldongAppStore
    @State private var showDisplaySettings: Bool = false
    @State private var showNotificationCenter: Bool = false
    @State private var headerLogoTapCount: Int = 0
    @State private var showStaffLoginSheet: Bool = false
    @State private var visitedTabs: Set<MainTab> = [.home]
    @State private var liveCardBodycamOrder: BookingItem? = nil
    @State private var liveCardGpsOrder: BookingItem? = nil
    @State private var liveCardChatOrder: BookingItem? = nil
    @State private var liveCardReceiptOrder: BookingItem? = nil
    @State private var dismissedExtraFeeRequestKey: String = ""
    @State private var globalExtraFeePaymentOrder: BookingItem? = nil

    private var activeOrderCount: Int {
        store.activeOrderCount
    }

    /// 💳 보호자 전역 중앙 추가 요금 결제 요청 모달 대상 (어느 탭/화면에 있더라도 미결제 추가금 발생 시 즉시 표시)
    private var pendingExtraFeeOrder: BookingItem? {
        guard !store.isGuestMode else { return nil }
        return store.orders.first { order in
            order.extraFeeAmount > 0 &&
            !order.extraFeePaid &&
            !order.status.contains("취소") &&
            !order.dispatchStatus.contains("취소") &&
            dismissedExtraFeeRequestKey != "\(order.id)_\(order.extraFeeAmount)"
        }
    }

    var body: some View {
        ZStack {
        VStack(spacing: 0) {
            // 1. 상단 웜 베이지 TopAppBar (Android BaldongMainScreen TopAppBar 동일)
            topHeaderBar

            // 1-2. 둘러보기(게스트) 모드 슬림 안내 배너
            if store.isGuestMode {
                HStack(spacing: 8) {
                    Image(systemName: "eye.fill")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundColor(BaldongTheme.accentSkyDark)
                    Text("둘러보기 모드 · 요금과 제휴병원을 자유롭게 확인하세요")
                        .font(.system(size: 11.5, weight: .semibold))
                        .foregroundColor(BaldongTheme.textBody)
                        .lineLimit(1)
                    Spacer(minLength: 4)
                    Button(action: {
                        store.requireLoginForAction("로그인 후 예약 및 실시간 케어를 이용하실 수 있습니다.")
                    }) {
                        Text("로그인/가입")
                            .font(.system(size: 11, weight: .bold))
                            .foregroundColor(.white)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 5)
                            .background(BaldongTheme.accentSky)
                            .cornerRadius(8)
                    }
                    .buttonStyle(.plain)
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .background(BaldongTheme.softSkyBg)
                .overlay(
                    Rectangle()
                        .frame(height: 1)
                        .foregroundColor(BaldongTheme.accentSky.opacity(0.25)),
                    alignment: .bottom
                )
            }

            // 2. 진행 중 예약이 있으면 실시간 동행 라이브 카드 표시 (이용내역 탭 및 둘러보기 모드에서는 숨김)
            if let active = store.activeOrder, store.selectedTab != .orders, !store.isGuestMode {
                activeOrderDirectCallBanner(order: active)
            }

            // 3. 메인 컨텐츠 (방문한 탭 유지로 0ms 즉시 탭 전환 + 스크롤 위치 보존)
            ZStack {
                BaldongTheme.background.ignoresSafeArea()
                if visitedTabs.contains(.home) {
                    HomeView()
                        .opacity(store.selectedTab == .home ? 1 : 0)
                        .allowsHitTesting(store.selectedTab == .home)
                        .accessibilityHidden(store.selectedTab != .home)
                        .zIndex(store.selectedTab == .home ? 1 : 0)
                }
                if visitedTabs.contains(.orders) {
                    OrdersView()
                        .opacity(store.selectedTab == .orders ? 1 : 0)
                        .allowsHitTesting(store.selectedTab == .orders)
                        .accessibilityHidden(store.selectedTab != .orders)
                        .zIndex(store.selectedTab == .orders ? 1 : 0)
                }
                if visitedTabs.contains(.myPet) {
                    MyPetView()
                        .opacity(store.selectedTab == .myPet ? 1 : 0)
                        .allowsHitTesting(store.selectedTab == .myPet)
                        .accessibilityHidden(store.selectedTab != .myPet)
                        .zIndex(store.selectedTab == .myPet ? 1 : 0)
                }
                if visitedTabs.contains(.myPage) {
                    MyPageView()
                        .opacity(store.selectedTab == .myPage ? 1 : 0)
                        .allowsHitTesting(store.selectedTab == .myPage)
                        .accessibilityHidden(store.selectedTab != .myPage)
                        .zIndex(store.selectedTab == .myPage ? 1 : 0)
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .onAppear {
                if !visitedTabs.contains(store.selectedTab) {
                    visitedTabs.insert(store.selectedTab)
                }
            }
            .onChange(of: store.selectedTab) { tab in
                if !visitedTabs.contains(tab) {
                    visitedTabs.insert(tab)
                }
            }

            // 4. 하단 웜 베이지 4개 탭 바 (🏠 홈 / 📅 예약 / 🐾 내 반려동물 / 👤 마이페이지)
            bottomNavigationBar
        }
        .baldongKeyboardDoneToolbar()
        .background(BaldongTheme.background.ignoresSafeArea())
        .sheet(isPresented: $store.isBookingSheetPresented) {
            BookingView()
                .environmentObject(store)
        }
        .sheet(isPresented: $showDisplaySettings) {
            DisplaySettingsSheet()
                .environmentObject(store)
        }
        .sheet(isPresented: $showNotificationCenter) {
            NotificationCenterSheet()
                .environmentObject(store)
        }
        .sheet(isPresented: $showStaffLoginSheet) {
            StaffQuickLoginSheet()
                .environmentObject(store)
        }
        .sheet(item: $liveCardBodycamOrder) { order in
            BodycamInfoSheet(order: store.liveOrder(for: order.id) ?? order)
                .environmentObject(store)
        }
        .sheet(item: $liveCardGpsOrder) { order in
            LiveGuardGpsMapSheet(order: store.liveOrder(for: order.id) ?? order)
                .environmentObject(store)
        }
        .sheet(item: $liveCardChatOrder) { order in
            OrderChatSheet(
                order: store.liveOrder(for: order.id) ?? order,
                isDriver: false,
                senderName: store.profile.ownerName.isEmpty ? "보호자님" : store.profile.ownerName
            )
        }
        .sheet(item: $liveCardReceiptOrder) { order in
            TransparentSettlementReceiptSheet(order: store.liveOrder(for: order.id) ?? order)
        }
        .sheet(item: $globalExtraFeePaymentOrder) { order in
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
                    globalExtraFeePaymentOrder = nil
                },
                onPaymentFail: { err in
                    store.showToast("추가 요금 결제가 취소/실패되었습니다: \(err)")
                    globalExtraFeePaymentOrder = nil
                }
            )
        }

        if let pendingOrder = pendingExtraFeeOrder,
           globalExtraFeePaymentOrder == nil,
           !store.isBookingSheetPresented {
            GuardianExtraFeeGlobalModalOverlay(
                order: pendingOrder,
                onPayNow: {
                    globalExtraFeePaymentOrder = pendingOrder
                },
                onLater: {
                    dismissedExtraFeeRequestKey = "\(pendingOrder.id)_\(pendingOrder.extraFeeAmount)"
                    store.showToast("예약 내역 탭에서 언제든지 추가 요금을 결제하실 수 있습니다.")
                }
            )
            .transition(.opacity)
            .zIndex(900)
        }
        }
    }

    private var topHeaderBar: some View {
        HStack(alignment: .center, spacing: 8) {
            VStack(alignment: .leading, spacing: 2) {
                if store.selectedTab == .home {
                    Button(action: {
                        headerLogoTapCount += 1
                        if headerLogoTapCount >= 5 {
                            headerLogoTapCount = 0
                            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                            showStaffLoginSheet = true
                            store.showToast("👨‍✈️ [업무 모드 활성화] 가드 및 관리자 로그인 창이 열렸습니다.")
                        }
                    }) {
                        HStack(spacing: 8) {
                            BaldongLogoView(size: 32)
                            VStack(alignment: .leading, spacing: 1) {
                                Text("발자국동행")
                                    .font(.system(size: 17, weight: .heavy))
                                    .foregroundColor(BaldongTheme.textPrimary)
                                Text("반려동물과 함께 걷는 따뜻한 길 🐾")
                                    .font(.system(size: 10.5, weight: .bold))
                                    .foregroundColor(BaldongTheme.accentOrange)
                                    .lineLimit(1)
                                    .minimumScaleFactor(0.82)
                            }
                        }
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                } else {
                    Text(store.selectedTab.headerTitle)
                        .font(.system(size: 18, weight: .bold))
                        .foregroundColor(BaldongTheme.textPrimary)
                }

                Text(store.locationStatusText)
                    .font(.system(size: 10, weight: .medium))
                    .foregroundColor(BaldongTheme.accentSky)
                    .lineLimit(1)
            }

            Spacer(minLength: 4)

            HStack(spacing: 6) {
                Button(action: { showDisplaySettings = true }) {
                    Image(systemName: "textformat.size")
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundColor(BaldongTheme.textPrimary)
                        .frame(width: 34, height: 34)
                        .background(Color.white.opacity(0.65))
                        .clipShape(Circle())
                }
                .accessibilityLabel("글씨 크기 설정")
                Button(action: { showNotificationCenter = true }) {
                    Image(systemName: "bell.fill")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundColor(BaldongTheme.textPrimary)
                        .frame(width: 34, height: 34)
                        .background(Color.white.opacity(0.65))
                        .clipShape(Circle())
                }
                .accessibilityLabel("알림 센터")
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 8)
        .background(BaldongTheme.background)
    }

    private func activeOrderStageIndex(for order: BookingItem) -> Int {
        let s = order.status
        if order.isCompleted || s.contains("동행 완료") || s.contains("안전 귀가") || s.contains("귀가 완료") { return 4 }
        if s.contains("귀가") || s.contains("복귀") || s.contains("진료 완료") { return 3 }
        if s.contains("병원 도착") || s.contains("진료 중") || s.contains("병원") || s.contains("진료") { return 2 }
        if s.contains("픽업") || s.contains("탑승") || s.contains("바디캠") { return 1 }
        return 0
    }

    private func activeOrderDirectCallBanner(order: BookingItem) -> some View {
        let guardProfile = AuthSecurityHelper.resolveGuardForBooking(
            assignedGuardName: order.assignedGuardName,
            vehicleInfo: order.vehicleInfo
        )
        let stageIdx = activeOrderStageIndex(for: order)
        let stageLabels = ["가드 출발", "픽업 완료", "병원 도착", "귀가 출발", "안전 귀가"]
        let isBodycamLive = !order.bodycamLiveUrl.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || (stageIdx >= 1 && stageIdx <= 3)

        return VStack(spacing: 8) {
            // 상단: LIVE 배지 + 아이·병원명 + 현재 상태
            HStack(spacing: 6) {
                Text(isBodycamLive ? "LIVE" : "진행중")
                    .font(.system(size: 9.5, weight: .heavy))
                    .foregroundColor(.white)
                    .padding(.horizontal, 6)
                    .padding(.vertical, 2.5)
                    .background(isBodycamLive ? BaldongTheme.accentRed : BaldongTheme.accentSky)
                    .cornerRadius(6)

                Text("\(order.petName) · \(order.hospitalName.isEmpty ? "병원 진료 동행" : order.hospitalName)")
                    .font(.system(size: 13, weight: .heavy))
                    .foregroundColor(.white)
                    .lineLimit(1)

                Spacer(minLength: 4)

                Text(order.status)
                    .font(.system(size: 10, weight: .bold))
                    .foregroundColor(Color(hex: 0x7DD3FC))
                    .padding(.horizontal, 7)
                    .padding(.vertical, 3)
                    .background(Color(hex: 0x1E293B))
                    .cornerRadius(6)
                    .overlay(RoundedRectangle(cornerRadius: 6).stroke(Color(hex: 0x38BDF8).opacity(0.5), lineWidth: 1))
                    .lineLimit(1)
            }

            // 중단: 가드·차량 정보 + 투명 정산 영수증 원터치
            HStack {
                Text("\(guardProfile.name) · \(order.vehicleInfo.isEmpty ? "발자국 안심케어카" : order.vehicleInfo)")
                    .font(.system(size: 11))
                    .foregroundColor(Color(hex: 0xCBD5E1))
                    .lineLimit(1)
                Spacer()
                Button(action: { liveCardReceiptOrder = order }) {
                    Text("🧾 투명 영수증")
                        .font(.system(size: 10, weight: .bold))
                        .foregroundColor(Color(hex: 0xFEF08A))
                        .padding(.horizontal, 7)
                        .padding(.vertical, 2.5)
                        .background(Color(hex: 0x1E293B))
                        .cornerRadius(6)
                        .overlay(RoundedRectangle(cornerRadius: 6).stroke(Color(hex: 0xFACC15).opacity(0.55), lineWidth: 1))
                }
                .buttonStyle(.plain)
            }

            // 5단계 미니 진행 바
            VStack(spacing: 4) {
                HStack(spacing: 4) {
                    ForEach(0..<stageLabels.count, id: \.self) { idx in
                        RoundedRectangle(cornerRadius: 2)
                            .fill(idx < stageIdx ? Color(hex: 0x10B981) : (idx == stageIdx ? Color(hex: 0x38BDF8) : Color(hex: 0x334155)))
                            .frame(height: 4)
                    }
                }
                HStack {
                    ForEach(0..<stageLabels.count, id: \.self) { idx in
                        Text(stageLabels[idx])
                            .font(.system(size: 9, weight: idx == stageIdx ? .bold : .regular))
                            .foregroundColor(idx <= stageIdx ? Color(hex: 0xE2E8F0) : Color(hex: 0x64748B))
                            .lineLimit(1)
                        if idx < stageLabels.count - 1 {
                            Spacer(minLength: 2)
                        }
                    }
                }
            }

            // 원터치 4종 빠른 실행 버튼 (바디캠 / 위치 / 가드 톡 / 전화)
            HStack(spacing: 6) {
                Button(action: { liveCardBodycamOrder = order }) {
                    HStack(spacing: 4) {
                        Image(systemName: "video.fill").font(.system(size: 11, weight: .bold))
                        Text("바디캠").font(.system(size: 11, weight: .heavy))
                    }
                    .foregroundColor(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 8)
                    .background(BaldongTheme.accentRed)
                    .cornerRadius(10)
                }
                .buttonStyle(.plain)

                Button(action: { liveCardGpsOrder = order }) {
                    HStack(spacing: 4) {
                        Image(systemName: "location.fill").font(.system(size: 11, weight: .bold))
                        Text("위치").font(.system(size: 11, weight: .bold))
                    }
                    .foregroundColor(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 8)
                    .background(BaldongTheme.accentSky)
                    .cornerRadius(10)
                }
                .buttonStyle(.plain)

                Button(action: { liveCardChatOrder = order }) {
                    HStack(spacing: 4) {
                        Image(systemName: "bubble.left.fill").font(.system(size: 11, weight: .bold))
                        Text("가드 톡").font(.system(size: 11, weight: .bold))
                    }
                    .foregroundColor(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 8)
                    .background(Color(hex: 0x0F766E))
                    .cornerRadius(10)
                }
                .buttonStyle(.plain)

                Button(action: { PhoneDialHelper.dial(guardProfile.phone) }) {
                    HStack(spacing: 4) {
                        Image(systemName: "phone.fill").font(.system(size: 11, weight: .bold))
                        Text("전화").font(.system(size: 11, weight: .bold))
                    }
                    .foregroundColor(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 8)
                    .background(Color(hex: 0x334155))
                    .cornerRadius(10)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(.horizontal, 13)
        .padding(.vertical, 11)
        .background(Color(hex: 0x0F172A))
        .cornerRadius(16)
        .overlay(
            RoundedRectangle(cornerRadius: 16)
                .stroke(isBodycamLive ? Color(hex: 0xEF4444) : Color(hex: 0x38BDF8), lineWidth: 1.2)
        )
        .shadow(color: Color.black.opacity(0.14), radius: 6, x: 0, y: 3)
        .padding(.horizontal, 12)
        .padding(.bottom, 6)
    }

    private var bottomNavigationBar: some View {
        VStack(spacing: 0) {
            Divider().background(BaldongTheme.border)
            HStack(spacing: 0) {
                ForEach(MainTab.allCases, id: \.self) { tab in
                    let isSelected = (store.selectedTab == tab)
                    Button(action: {
                        if store.isGuestMode && tab != .home {
                            store.requireLoginForAction("로그인 후 \(tab.title) 메뉴를 이용하실 수 있습니다.")
                            return
                        }
                        if store.selectedTab != tab {
                            store.selectedTab = tab
                        }
                    }) {
                        VStack(spacing: 3) {
                            ZStack(alignment: .topTrailing) {
                                Image(systemName: tab.sfSymbol)
                                    .font(.system(size: 19, weight: isSelected ? .bold : .medium))
                                    .foregroundColor(isSelected ? BaldongTheme.accentSky : BaldongTheme.textSecondary)
                                    .frame(width: 28, height: 22)
                                if tab == .orders && activeOrderCount > 0 {
                                    Text(activeOrderCount > 9 ? "9+" : "\(activeOrderCount)")
                                        .font(.system(size: 9, weight: .heavy))
                                        .foregroundColor(.white)
                                        .padding(.horizontal, 4)
                                        .padding(.vertical, 1)
                                        .background(BaldongTheme.accentRed)
                                        .clipShape(Capsule())
                                        .offset(x: 6, y: -4)
                                }
                            }
                            Text(tab.title)
                                .font(.system(size: 11, weight: isSelected ? .bold : .medium))
                                .foregroundColor(isSelected ? BaldongTheme.accentSky : BaldongTheme.textSecondary)
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                    }
                    .buttonStyle(.plain)
                }
            }
            .background(BaldongTheme.background)
        }
    }
}

// MARK: - 큰 글씨 모드 설정 시트 (Android DisplaySettingsDialog 동일)
struct DisplaySettingsSheet: View {
    @EnvironmentObject private var store: BaldongAppStore
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 16) {
                VStack(alignment: .leading, spacing: 10) {
                    Text("🔤 시니어 큰 글씨 모드")
                        .font(.headline)
                    Text("글씨가 작아서 보기 불편하실 때 켜시면 모든 화면의 텍스트가 크고 선명하게 표시됩니다.")
                        .font(.caption)
                        .foregroundColor(BaldongTheme.textSecondary)

                    Toggle("큰 글씨 모드 사용", isOn: Binding(
                        get: { store.isLargeFontMode },
                        set: { store.toggleLargeFontMode($0) }
                    ))
                    .tint(BaldongTheme.accentSky)
                }
                .baldongCard()

                Spacer()
            }
            .padding(16)
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("화면 글씨 크기 설정")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("완료") { dismiss() }
                }
            }
        }
    }
}

// MARK: - 알림 센터 시트 (Android NotificationCenterDialog 동일)
struct NotificationCenterSheet: View {
    @EnvironmentObject private var store: BaldongAppStore
    @Environment(\.dismiss) private var dismiss
    @State private var receiptTargetOrder: BookingItem? = nil

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    VStack(alignment: .leading, spacing: 6) {
                        Text("📢 운영시간 및 긴급출동 안내")
                            .font(.subheadline.bold())
                            .foregroundColor(BaldongTheme.accentRedDark)
                        Text("발자국동행은 연중무휴 09:00 ~ 19:00 운영합니다. 긴급출동 역시 운영시간 내 최우선 배차됩니다.")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textBody)
                    }
                    .baldongCard(borderColor: BaldongTheme.softRedBorder)

                    VStack(alignment: .leading, spacing: 6) {
                        Text("💰 현재 보유 포인트: \(BaldongTheme.formatPoints(store.profile.points))")
                            .font(.subheadline.bold())
                            .foregroundColor(BaldongTheme.accentAmber)
                        Text("예약 결제 시 1P = 1원으로 즉시 차감 사용 가능합니다.")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)
                    }
                    .baldongCard(borderColor: BaldongTheme.accentAmber)

                    if let active = store.activeOrder {
                        VStack(alignment: .leading, spacing: 6) {
                            Text("🚗 진행 중인 동행 알림")
                                .font(.subheadline.bold())
                                .foregroundColor(BaldongTheme.accentSky)
                            Text("\(active.petName) → \(active.hospitalName) (\(active.status))")
                                .font(.caption.bold())
                            Text("예약 시각: \(active.time)")
                                .font(.caption2)
                                .foregroundColor(BaldongTheme.textSecondary)
                            Button {
                                receiptTargetOrder = active
                            } label: {
                                Text("🧾 투명 정산 영수증 보기 (PNG 공유·저장)")
                                    .font(.caption.bold())
                                    .foregroundColor(.white)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 8)
                                    .background(BaldongTheme.accentSky)
                                    .cornerRadius(8)
                            }
                            .padding(.top, 4)
                        }
                        .baldongCard(borderColor: BaldongTheme.accentSky)
                    } else if let latestCompleted = store.orders.first(where: { $0.isCompleted && !$0.isCancelled }) {
                        VStack(alignment: .leading, spacing: 6) {
                            Text("🧾 최근 완료 동행 투명 정산 영수증")
                                .font(.subheadline.bold())
                                .foregroundColor(BaldongTheme.accentTealDark)
                            Text("\(latestCompleted.petName) · \(latestCompleted.hospitalName) (\(latestCompleted.estimatedPrice))")
                                .font(.caption.bold())
                            Button {
                                receiptTargetOrder = latestCompleted
                            } label: {
                                Text("🧾 투명 정산 영수증 (카카오내비 · PNG 저장/공유)")
                                    .font(.caption.bold())
                                    .foregroundColor(.white)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 8)
                                    .background(BaldongTheme.accentTeal)
                                    .cornerRadius(8)
                            }
                            .padding(.top, 4)
                        }
                        .baldongCard(borderColor: BaldongTheme.softGreenBorder)
                    }
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("🔔 알림 센터")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
            .sheet(item: $receiptTargetOrder) { order in
                TransparentSettlementReceiptSheet(order: order)
            }
        }
    }
}

// MARK: - 💳 보호자 전역 중앙 추가 요금 결제 요청 모달 (Android GuardianExtraFeeGlobalModalDialog 1:1)
struct GuardianExtraFeeGlobalModalOverlay: View {
    let order: BookingItem
    let onPayNow: () -> Void
    let onLater: () -> Void

    private var resolvedGuardName: String {
        let raw = order.assignedGuardName.trimmingCharacters(in: .whitespacesAndNewlines)
        return raw.isEmpty ? "전담 발동 가드" : raw
    }

    private var resolvedReason: String {
        let raw = order.extraFeeReason.trimmingCharacters(in: .whitespacesAndNewlines)
        return raw.isEmpty ? "병원 기본 대기 30분 초과 또는 현장 추가 정산" : raw
    }

    var body: some View {
        ZStack {
            Color.black.opacity(0.55)
                .ignoresSafeArea()
                .onTapGesture { onLater() }

            VStack(spacing: 0) {
                // 상단 앰버 헤더
                VStack(alignment: .leading, spacing: 6) {
                    HStack(spacing: 6) {
                        Text("💳 현장 추가 요금 요청")
                            .font(.system(size: 11, weight: .heavy))
                            .foregroundColor(Color(hex: 0x7C2D12))
                            .padding(.horizontal, 8)
                            .padding(.vertical, 3)
                            .background(Color(hex: 0xFEF3C7))
                            .cornerRadius(6)
                        Spacer()
                        Button(action: onLater) {
                            Image(systemName: "xmark")
                                .font(.system(size: 13, weight: .bold))
                                .foregroundColor(.white.opacity(0.9))
                                .padding(4)
                        }
                        .buttonStyle(.plain)
                    }

                    Text("현장 추가 요금 결제 요청이 도착했습니다")
                        .font(.system(size: 16.5, weight: .heavy))
                        .foregroundColor(.white)
                    Text("대기시간 패키지 미선택 또는 현장 초과 발생 시 가드가 요청한 정산 안내입니다.")
                        .font(.system(size: 11, weight: .medium))
                        .foregroundColor(.white.opacity(0.9))
                }
                .padding(.horizontal, 18)
                .padding(.vertical, 16)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(
                    LinearGradient(
                        colors: [Color(hex: 0xEA580C), Color(hex: 0xD97706)],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    )
                )

                VStack(alignment: .leading, spacing: 12) {
                    // 예약 대상 & 담당 가드 요약
                    VStack(alignment: .leading, spacing: 5) {
                        HStack(spacing: 6) {
                            Text("🐾")
                            Text("\(order.petName) · \(order.hospitalName.isEmpty ? "동물병원 동행" : order.hospitalName)")
                                .font(.system(size: 13, weight: .bold))
                                .foregroundColor(BaldongTheme.textPrimary)
                                .lineLimit(1)
                        }
                        HStack(spacing: 8) {
                            Text("담당 가드: \(resolvedGuardName)")
                                .font(.system(size: 11.5, weight: .semibold))
                                .foregroundColor(BaldongTheme.textSecondary)
                            Spacer()
                            Text(order.status)
                                .font(.system(size: 10.5, weight: .bold))
                                .foregroundColor(BaldongTheme.accentSkyDark)
                                .padding(.horizontal, 7)
                                .padding(.vertical, 2.5)
                                .background(BaldongTheme.softSkyBg)
                                .cornerRadius(6)
                        }
                    }
                    .padding(11)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(BaldongTheme.softCardBg)
                    .cornerRadius(12)
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))

                    // 청구 사유 & 결제 금액 강조 박스
                    VStack(alignment: .leading, spacing: 8) {
                        Text("청구 사유")
                            .font(.system(size: 11, weight: .bold))
                            .foregroundColor(Color(hex: 0x9A3412))
                        Text(resolvedReason)
                            .font(.system(size: 13, weight: .bold))
                            .foregroundColor(BaldongTheme.textPrimary)
                            .fixedSize(horizontal: false, vertical: true)

                        Divider().background(Color(hex: 0xFDBA74))

                        HStack(alignment: .firstTextBaseline) {
                            Text("추가 결제 요청 금액")
                                .font(.system(size: 12.5, weight: .bold))
                                .foregroundColor(Color(hex: 0x9A3412))
                            Spacer()
                            Text("+\(BaldongTheme.formatWon(order.extraFeeAmount))")
                                .font(.system(size: 22, weight: .heavy))
                                .foregroundColor(Color(hex: 0xDC2626))
                        }

                        Text("※ 기본 30분 무료 대기 초과 시 10분당 3,000원 / 30분당 8,000원 · 결제 완료 시 영수증이 예약 내역에 자동 기록됩니다.")
                            .font(.system(size: 10.5))
                            .foregroundColor(Color(hex: 0x9A3412))
                            .lineSpacing(2)
                    }
                    .padding(13)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(Color(hex: 0xFFF7ED))
                    .cornerRadius(12)
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color(hex: 0xFB923C), lineWidth: 1.4))

                    // 하단 버튼 2개
                    HStack(spacing: 10) {
                        Button(action: onLater) {
                            Text("나중에 보기")
                                .font(.system(size: 13.5, weight: .bold))
                                .foregroundColor(BaldongTheme.textBody)
                                .frame(maxWidth: .infinity)
                                .frame(height: 46)
                                .background(BaldongTheme.softSlateBg)
                                .cornerRadius(12)
                        }
                        .buttonStyle(.plain)

                        Button(action: onPayNow) {
                            Text("💳 바로 결제하기")
                                .font(.system(size: 14, weight: .heavy))
                                .foregroundColor(.white)
                                .frame(maxWidth: .infinity)
                                .frame(height: 46)
                                .background(Color(hex: 0xEA580C))
                                .cornerRadius(12)
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(16)
                .background(Color.white)
            }
            .clipShape(RoundedRectangle(cornerRadius: 20))
            .shadow(color: Color.black.opacity(0.24), radius: 18, x: 0, y: 8)
            .padding(.horizontal, 20)
        }
    }
}
