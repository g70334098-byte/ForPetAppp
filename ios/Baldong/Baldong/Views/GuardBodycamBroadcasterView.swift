import SwiftUI
import AVFoundation
import VideoToolbox
import Combine
import UIKit
#if canImport(HaishinKit) && canImport(RTMPHaishinKit)
import HaishinKit
import RTMPHaishinKit
#endif

// MARK: - 송출 화질 프리셋
enum IOSBroadcastQuality: String, CaseIterable, Identifiable {
    case hd720p = "720p 안정 (2.5Mbps)"
    case fhd1080p = "1080p 고화질 (4.5Mbps)"

    var id: String { rawValue }
    var width: Int { self == .hd720p ? 1280 : 1920 }
    var height: Int { self == .hd720p ? 720 : 1080 }
    var bitRate: Int { self == .hd720p ? 2_500_000 : 4_500_000 }
    var sessionPreset: AVCaptureSession.Preset { self == .hd720p ? .hd1280x720 : .hd1920x1080 }
}

enum IOSBroadcastState: Equatable {
    case idle
    case connecting
    case live
    case error
}

// MARK: - HaishinKit 2.3.x (RTMPHaishinKit) RTMPS 직접 송출 컨트롤러
final class GuardRTMPSBroadcasterController: NSObject, ObservableObject {
    @Published var state: IOSBroadcastState = .idle
    @Published var statusMessage: String = "대기 중 · 카메라 준비됨"
    @Published var isMuted: Bool = false
    @Published var isTorchOn: Bool = false
    @Published var cameraPosition: AVCaptureDevice.Position = .back
    @Published var elapsedSeconds: Int = 0
    @Published var permissionsGranted: Bool = false

    private var timer: Timer?
    private var onLiveStateChanged: ((Bool) -> Void)?

    #if canImport(HaishinKit) && canImport(RTMPHaishinKit)
    private let mediaMixer = MediaMixer()
    private let rtmpConnection = RTMPConnection()
    private lazy var rtmpStream = RTMPStream(connection: rtmpConnection)
    private weak var attachedView: MTHKView?
    private weak var linkedPreviewView: MTHKView?
    private var isOutputLinked: Bool = false
    private var captureSetupTask: Task<Void, Never>?
    private var broadcastTask: Task<Void, Never>?
    private var connectionStatusTask: Task<Void, Never>?
    #endif

    override init() {
        super.init()
        checkExistingPermissions()
    }

    deinit {
        timer?.invalidate()
        timer = nil
        #if canImport(HaishinKit) && canImport(RTMPHaishinKit)
        captureSetupTask?.cancel()
        broadcastTask?.cancel()
        connectionStatusTask?.cancel()
        let mixer = mediaMixer
        let conn = rtmpConnection
        let stream = rtmpStream
        Task {
            _ = try? await stream.close()
            try? await conn.close()
            try? await mixer.attachVideo(nil, track: 0)
            try? await mixer.attachAudio(nil, track: 0)
            await mixer.stopRunning()
        }
        #endif
    }

    func checkExistingPermissions() {
        let cam = AVCaptureDevice.authorizationStatus(for: .video)
        let mic = AVCaptureDevice.authorizationStatus(for: .audio)
        DispatchQueue.main.async {
            self.permissionsGranted = (cam == .authorized && mic == .authorized)
        }
    }

    func requestPermissionsAndPrepare(quality: IOSBroadcastQuality) {
        AVCaptureDevice.requestAccess(for: .video) { [weak self] camOk in
            AVCaptureDevice.requestAccess(for: .audio) { micOk in
                DispatchQueue.main.async {
                    guard let self = self else { return }
                    self.permissionsGranted = camOk && micOk
                    if self.permissionsGranted {
                        self.configureCaptureSession(quality: quality)
                    } else {
                        self.statusMessage = "카메라·마이크 권한이 거부되었습니다. 아이폰 설정에서 허용해 주세요."
                    }
                }
            }
        }
    }

    #if canImport(HaishinKit) && canImport(RTMPHaishinKit)
    func attachPreview(_ view: MTHKView, quality: IOSBroadcastQuality) {
        attachedView = view
        view.videoGravity = .resizeAspectFill
        if permissionsGranted {
            configureCaptureSession(quality: quality)
        }
    }
    #endif

    func configureCaptureSession(quality: IOSBroadcastQuality) {
        #if canImport(HaishinKit) && canImport(RTMPHaishinKit)
        captureSetupTask?.cancel()
        captureSetupTask = Task { [weak self] in
            await self?.configureCaptureSessionAsync(quality: quality)
        }
        #else
        DispatchQueue.main.async {
            self.statusMessage = "Xcode에서 HaishinKit 패키지가 리졸브되면 카메라 미리보기가 활성화됩니다."
        }
        #endif
    }

    #if canImport(HaishinKit) && canImport(RTMPHaishinKit)
    private func configureCaptureSessionAsync(quality: IOSBroadcastQuality) async {
        guard !Task.isCancelled else { return }
        let session = AVAudioSession.sharedInstance()
        do {
            #if compiler(>=6.2)
            let bluetoothOption: AVAudioSession.CategoryOptions = .allowBluetoothHFP
            #else
            let bluetoothOption: AVAudioSession.CategoryOptions = .allowBluetooth
            #endif
            try session.setCategory(.playAndRecord, mode: .default, options: [.defaultToSpeaker, bluetoothOption])
            try session.setActive(true)
        } catch {
            await MainActor.run {
                self.statusMessage = "오디오 세션 설정 오류: \(error.localizedDescription)"
            }
        }

        guard !Task.isCancelled else { return }
        if !isOutputLinked {
            await mediaMixer.addOutput(rtmpStream)
            isOutputLinked = true
        }
        if let view = attachedView, linkedPreviewView !== view {
            if let oldView = linkedPreviewView {
                await rtmpStream.removeOutput(oldView)
            }
            await rtmpStream.addOutput(view)
            linkedPreviewView = view
        }

        guard !Task.isCancelled else { return }
        await mediaMixer.setSessionPreset(quality.sessionPreset)
        try? await mediaMixer.setFrameRate(30)
        await mediaMixer.setAudioMixerSettings(AudioMixerSettings(isMuted: isMuted))

        let videoSettings = VideoCodecSettings(
            videoSize: CGSize(width: quality.width, height: quality.height),
            bitRate: quality.bitRate,
            profileLevel: kVTProfileLevel_H264_High_AutoLevel as String,
            scalingMode: .trim,
            bitRateMode: .average,
            maxKeyFrameIntervalDuration: 2,
            allowFrameReordering: nil,
            isHardwareAcceleratedEnabled: true
        )
        try? await rtmpStream.setVideoSettings(videoSettings)
        try? await rtmpStream.setAudioSettings(AudioCodecSettings(bitRate: 128 * 1000))

        if let audioDevice = AVCaptureDevice.default(for: .audio) {
            do {
                try await mediaMixer.attachAudio(audioDevice, track: 0)
            } catch {
                await MainActor.run {
                    self.statusMessage = "마이크 연결 오류: \(error.localizedDescription)"
                }
            }
        }

        await attachSelectedCameraAsync()
        await mediaMixer.startRunning()
    }

    private func attachSelectedCameraAsync() async {
        let isFront = (cameraPosition == .front)
        let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: cameraPosition)
            ?? AVCaptureDevice.default(for: .video)
        do {
            try await mediaMixer.attachVideo(device, track: 0) { unit in
                unit.isVideoMirrored = isFront
                unit.preferredVideoStabilizationMode = .standard
            }
        } catch {
            await MainActor.run {
                self.statusMessage = "카메라 연결 오류: \(error.localizedDescription)"
            }
        }
    }
    #endif

    func startBroadcast(
        serverUrl: String,
        streamKey: String,
        quality: IOSBroadcastQuality,
        onLiveChanged: @escaping (Bool) -> Void
    ) {
        self.onLiveStateChanged = onLiveChanged
        #if canImport(HaishinKit) && canImport(RTMPHaishinKit)
        broadcastTask?.cancel()
        connectionStatusTask?.cancel()

        DispatchQueue.main.async {
            self.state = .connecting
            self.statusMessage = "YouTube RTMPS 서버 연결 중..."
            UIApplication.shared.isIdleTimerDisabled = true
        }

        broadcastTask = Task { [weak self] in
            guard let self = self else { return }
            self.captureSetupTask?.cancel()
            await self.configureCaptureSessionAsync(quality: quality)
            guard !Task.isCancelled else { return }

            self.connectionStatusTask = Task { [weak self] in
                guard let self = self else { return }
                let statuses = await self.rtmpConnection.status
                for await status in statuses {
                    guard !Task.isCancelled else { break }
                    if status.code == RTMPConnection.Code.connectClosed.rawValue {
                        await MainActor.run {
                            let wasLive = (self.state == .live)
                            self.stopTimer()
                            UIApplication.shared.isIdleTimerDisabled = false
                            self.state = .idle
                            self.statusMessage = "송출 연결 종료됨"
                            if wasLive {
                                self.onLiveStateChanged?(false)
                            }
                        }
                    } else if status.code == RTMPConnection.Code.connectFailed.rawValue ||
                              status.code == RTMPConnection.Code.connectRejected.rawValue {
                        await MainActor.run {
                            self.stopTimer()
                            UIApplication.shared.isIdleTimerDisabled = false
                            self.state = .error
                            self.statusMessage = "YouTube 연결 실패(\(status.code)) · 스트림 키와 24시간 활성화를 확인해 주세요."
                            self.onLiveStateChanged?(false)
                        }
                    }
                }
            }

            do {
                _ = try await self.rtmpConnection.connect(serverUrl)
                guard !Task.isCancelled else { return }
                await MainActor.run {
                    self.statusMessage = "YouTube 인증 완료 · 영상 송출 시작 중..."
                }
                _ = try await self.rtmpStream.publish(streamKey)
                guard !Task.isCancelled else { return }
                await MainActor.run {
                    self.state = .live
                    self.statusMessage = "🔴 YouTube 실시간 바디캠 송출 중!"
                    self.startTimer()
                    self.onLiveStateChanged?(true)
                }
            } catch {
                guard !Task.isCancelled else { return }
                await MainActor.run {
                    self.stopTimer()
                    UIApplication.shared.isIdleTimerDisabled = false
                    self.state = .error
                    self.statusMessage = "YouTube 송출 연결 오류: \(error.localizedDescription)"
                    self.onLiveStateChanged?(false)
                }
            }
        }
        #else
        DispatchQueue.main.async {
            self.state = .error
            self.statusMessage = "HaishinKit SPM 패키지가 링크되지 않았습니다. Xcode에서 Package Dependencies를 확인해 주세요."
        }
        #endif
    }

    func stopBroadcast(userInitiated: Bool = true) {
        stopTimer()
        let wasLiveOrConnecting = (state == .live || state == .connecting)
        #if canImport(HaishinKit) && canImport(RTMPHaishinKit)
        broadcastTask?.cancel()
        broadcastTask = nil
        connectionStatusTask?.cancel()
        connectionStatusTask = nil
        let conn = rtmpConnection
        let stream = rtmpStream
        Task {
            _ = try? await stream.close()
            try? await conn.close()
        }
        #endif
        setTorch(enabled: false)
        DispatchQueue.main.async {
            UIApplication.shared.isIdleTimerDisabled = false
            self.state = .idle
            self.elapsedSeconds = 0
            if userInitiated {
                self.statusMessage = "송출 종료됨 · 유튜브 보관함에 자동 저장됩니다."
            }
            if wasLiveOrConnecting {
                self.onLiveStateChanged?(false)
            }
        }
    }

    func toggleMute() {
        isMuted.toggle()
        let muted = isMuted
        #if canImport(HaishinKit) && canImport(RTMPHaishinKit)
        Task { [weak self] in
            await self?.mediaMixer.setAudioMixerSettings(AudioMixerSettings(isMuted: muted))
        }
        #endif
    }

    func switchCamera() {
        setTorch(enabled: false)
        cameraPosition = (cameraPosition == .back) ? .front : .back
        #if canImport(HaishinKit) && canImport(RTMPHaishinKit)
        Task { [weak self] in
            await self?.attachSelectedCameraAsync()
        }
        #endif
    }

    func toggleTorch() {
        setTorch(enabled: !isTorchOn)
    }

    private func setTorch(enabled: Bool) {
        guard cameraPosition == .back,
              let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back),
              device.hasTorch else {
            DispatchQueue.main.async { self.isTorchOn = false }
            return
        }
        do {
            try device.lockForConfiguration()
            device.torchMode = enabled ? .on : .off
            device.unlockForConfiguration()
            DispatchQueue.main.async { self.isTorchOn = enabled }
        } catch {
            DispatchQueue.main.async { self.isTorchOn = false }
        }
    }

    func teardown() {
        stopBroadcast(userInitiated: false)
        #if canImport(HaishinKit) && canImport(RTMPHaishinKit)
        captureSetupTask?.cancel()
        captureSetupTask = nil
        let mixer = mediaMixer
        let stream = rtmpStream
        let view = linkedPreviewView ?? attachedView
        isOutputLinked = false
        linkedPreviewView = nil
        Task {
            try? await mixer.attachVideo(nil, track: 0)
            try? await mixer.attachAudio(nil, track: 0)
            await mixer.stopRunning()
            await mixer.removeOutput(stream)
            if let view = view {
                await stream.removeOutput(view)
            }
        }
        #endif
    }

    private func startTimer() {
        stopTimer()
        elapsedSeconds = 0
        timer = Timer.scheduledTimer(withTimeInterval: 1.0, repeats: true) { [weak self] _ in
            DispatchQueue.main.async {
                self?.elapsedSeconds += 1
            }
        }
    }

    private func stopTimer() {
        timer?.invalidate()
        timer = nil
    }
}

// MARK: - SwiftUI Metal 카메라 프리뷰 래퍼
private struct HaishinPreviewRepresentable: UIViewRepresentable {
    @ObservedObject var controller: GuardRTMPSBroadcasterController
    let quality: IOSBroadcastQuality

    func makeUIView(context: Context) -> UIView {
        #if canImport(HaishinKit) && canImport(RTMPHaishinKit)
        let view = MTHKView(frame: .zero)
        view.backgroundColor = .black
        controller.attachPreview(view, quality: quality)
        return view
        #else
        let placeholder = UIView()
        placeholder.backgroundColor = .black
        return placeholder
        #endif
    }

    func updateUIView(_ uiView: UIView, context: Context) {}
}

// MARK: - 가드 앱 내장 YouTube RTMPS 직접 바디캠 송출 화면 (Android 1:1)
struct GuardBodycamBroadcasterView: View {
    @Environment(\.dismiss) private var dismiss
    @StateObject private var controller = GuardRTMPSBroadcasterController()

    let slot: GuardSlot
    var guardDocId: String? = nil
    let guardName: String
    let carPlate: String
    let liveLat: Double
    let liveLng: Double
    let activeOrders: [BookingItem]
    let onSyncedWatchUrl: ([String], String) -> Void

    private var resolvedGuardDocId: String {
        let g = guardDocId?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        return g.isEmpty ? slot.rawValue : g
    }

    @State private var ingestUrl: String = YouTubeStreamHelper.defaultIngestURL
    @State private var streamKey: String = ""
    @State private var watchUrl: String = ""
    @State private var showStreamKey: Bool = false
    @State private var showSettingsOverlay: Bool = false
    @State private var selectedQuality: IOSBroadcastQuality = .hd720p
    @State private var syncAllActiveOrders: Bool = true
    @State private var selectedOrderId: String = ""
    @State private var toastMessage: String? = nil

    private var targetOrderIds: [String] {
        if syncAllActiveOrders {
            return activeOrders.map { $0.id }
        }
        return selectedOrderId.isEmpty ? [] : [selectedOrderId]
    }

    private var elapsedFormatted: String {
        let h = controller.elapsedSeconds / 3600
        let m = (controller.elapsedSeconds % 3600) / 60
        let s = controller.elapsedSeconds % 60
        return String(format: "%02d:%02d:%02d", h, m, s)
    }

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()

            // 1. 풀스크린 실시간 카메라 프리뷰
            if controller.permissionsGranted {
                HaishinPreviewRepresentable(controller: controller, quality: selectedQuality)
                    .ignoresSafeArea()
            } else {
                VStack(spacing: 14) {
                    Text("📹").font(.system(size: 48))
                    Text("바디캠 직접 송출을 위해 카메라·마이크 권한이 필요합니다")
                        .font(.system(size: 15, weight: .bold))
                        .foregroundColor(.white)
                        .multilineTextAlignment(.center)
                    Button {
                        controller.requestPermissionsAndPrepare(quality: selectedQuality)
                    } label: {
                        Text("권한 허용하기")
                            .font(.subheadline.bold())
                            .foregroundColor(.white)
                            .padding(.horizontal, 20)
                            .padding(.vertical, 12)
                            .background(Color.red)
                            .cornerRadius(12)
                    }
                }
                .padding(24)
            }

            // 2. 상단 HUD + 하단 컨트롤 오버레이
            VStack(spacing: 0) {
                topHudBar
                Spacer()
                bottomControlBar
            }

            // 3. 유튜브 스트림 키 & 시청 링크 설정 카드
            if showSettingsOverlay {
                Color.black.opacity(0.45)
                    .ignoresSafeArea()
                    .onTapGesture {
                        hideKeyboard()
                    }
                settingsOverlayCard
                    .padding(.horizontal, 16)
            }

            // 4. 인앱 토스트 배너
            if let toast = toastMessage {
                VStack {
                    Spacer()
                    Text(toast)
                        .font(.caption.bold())
                        .foregroundColor(.white)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 9)
                        .background(Color.black.opacity(0.82))
                        .cornerRadius(20)
                        .padding(.bottom, 130)
                }
                .transition(.opacity)
            }
        }
        .onAppear {
            let saved = YouTubeStreamHelper.loadGuardConfig(accountId: resolvedGuardDocId)
            ingestUrl = saved.ingestUrl
            streamKey = saved.streamKey
            watchUrl = saved.watchUrl
            selectedOrderId = activeOrders.first?.id ?? ""
            if saved.streamKey.isEmpty {
                showSettingsOverlay = true
            }
            controller.requestPermissionsAndPrepare(quality: selectedQuality)
        }
        .onDisappear {
            controller.teardown()
        }
    }

    private var topHudBar: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack {
                Text(statusBadgeTitle)
                    .font(.system(size: 11.5, weight: .heavy))
                    .foregroundColor(.white)
                    .padding(.horizontal, 9)
                    .padding(.vertical, 5)
                    .background(statusBadgeColor)
                    .cornerRadius(6)

                Spacer()

                Button {
                    showSettingsOverlay.toggle()
                } label: {
                    Text("⚙️ 키/링크 설정")
                        .font(.system(size: 11.5, weight: .bold))
                        .foregroundColor(.white)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(Color.white.opacity(0.2))
                        .cornerRadius(8)
                }

                Button {
                    dismiss()
                } label: {
                    Text("✕ 닫기")
                        .font(.system(size: 11.5, weight: .bold))
                        .foregroundColor(.white)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(Color.white.opacity(0.2))
                        .cornerRadius(8)
                }
            }

            Text("\(guardName) · \(controller.statusMessage)")
                .font(.system(size: 11))
                .foregroundColor(Color.white.opacity(0.88))
                .lineLimit(2)
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .background(Color.black.opacity(0.6))
    }

    private var bottomControlBar: some View {
        VStack(spacing: 12) {
            HStack(spacing: 36) {
                controlCircleButton(emoji: "🔄", label: "전/후면", activeColor: nil) {
                    controller.switchCamera()
                }
                controlCircleButton(
                    emoji: controller.isMuted ? "🔇" : "🎙️",
                    label: controller.isMuted ? "음소거됨" : "마이크 ON",
                    activeColor: controller.isMuted ? .red : nil
                ) {
                    controller.toggleMute()
                }
                controlCircleButton(
                    emoji: "🔦",
                    label: controller.isTorchOn ? "라이트 ON" : "라이트",
                    activeColor: controller.isTorchOn ? .orange : nil
                ) {
                    controller.toggleTorch()
                }
            }

            let isLiveOrConnecting = (controller.state == .live || controller.state == .connecting)
            Button {
                if isLiveOrConnecting {
                    controller.stopBroadcast(userInitiated: true)
                } else {
                    handleStartBroadcast()
                }
            } label: {
                Text(mainButtonTitle)
                    .font(.system(size: 15, weight: .heavy))
                    .foregroundColor(.white)
                    .frame(maxWidth: .infinity)
                    .frame(height: 52)
                    .background(isLiveOrConnecting ? Color(red: 0.28, green: 0.33, blue: 0.41) : Color.red)
                    .cornerRadius(14)
            }
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 14)
        .background(Color.black.opacity(0.68))
    }

    private func controlCircleButton(emoji: String, label: String, activeColor: Color?, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 4) {
                Text(emoji)
                    .font(.system(size: 18))
                    .frame(width: 44, height: 44)
                    .background(activeColor ?? Color.white.opacity(0.2))
                    .clipShape(Circle())
                Text(label)
                    .font(.system(size: 10.5))
                    .foregroundColor(.white)
            }
        }
    }

    private var settingsOverlayCard: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 11) {
                HStack {
                    Text("🎬 YouTube RTMPS 바디캠 설정")
                        .font(.system(size: 15, weight: .heavy))
                        .foregroundColor(.white)
                    Spacer()
                    Button("닫기 ✕") {
                        hideKeyboard()
                        showSettingsOverlay = false
                    }
                    .font(.caption.bold())
                    .foregroundColor(Color.white.opacity(0.7))
                }

                Text("💡 구독자 0명도 송출 가능 (유튜브 스튜디오 최초 라이브 24시간 활성화 1회 필요)\n🔒 스트림 키는 이 아이폰에만 로컬 저장되며 보호자·서버로 전송되지 않습니다.")
                    .font(.system(size: 11))
                    .foregroundColor(Color(red: 0.73, green: 0.90, blue: 0.99))
                    .padding(10)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(Color.white.opacity(0.08))
                    .cornerRadius(10)

                VStack(alignment: .leading, spacing: 5) {
                    Text("RTMPS 서버 URL (기본값 권장)")
                        .font(.caption.bold())
                        .foregroundColor(Color.white.opacity(0.8))
                    TextField(YouTubeStreamHelper.defaultIngestURL, text: $ingestUrl)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled(true)
                        .padding(10)
                        .background(Color.white.opacity(0.12))
                        .foregroundColor(.white)
                        .cornerRadius(8)
                }

                VStack(alignment: .leading, spacing: 5) {
                    HStack {
                        Text("유튜브 스트림 키 (필수 · 로컬 전용)")
                            .font(.caption.bold())
                            .foregroundColor(Color(red: 0.99, green: 0.65, blue: 0.65))
                        Spacer()
                        Button(showStreamKey ? "숨기기" : "보기") {
                            showStreamKey.toggle()
                        }
                        .font(.caption2.bold())
                        .foregroundColor(Color(red: 0.22, green: 0.74, blue: 0.97))
                    }
                    Group {
                        if showStreamKey {
                            TextField("xxxx-xxxx-xxxx-xxxx-xxxx", text: $streamKey)
                        } else {
                            SecureField("xxxx-xxxx-xxxx-xxxx-xxxx", text: $streamKey)
                        }
                    }
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled(true)
                    .padding(10)
                    .background(Color.white.opacity(0.12))
                    .foregroundColor(.white)
                    .cornerRadius(8)
                }

                VStack(alignment: .leading, spacing: 5) {
                    Text("보호자·관제실 시청용 유튜브 링크 또는 채널 ID")
                        .font(.caption.bold())
                        .foregroundColor(Color(red: 0.53, green: 0.94, blue: 0.67))
                    TextField("https://youtube.com/live/... 또는 UC채널ID", text: $watchUrl)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled(true)
                        .keyboardType(.URL)
                        .padding(10)
                        .background(Color.white.opacity(0.12))
                        .foregroundColor(.white)
                        .cornerRadius(8)
                }

                VStack(alignment: .leading, spacing: 6) {
                    Text("송출 화질 (차량 이동 중 720p 권장)")
                        .font(.caption.bold())
                        .foregroundColor(Color.white.opacity(0.8))
                    HStack(spacing: 8) {
                        ForEach(IOSBroadcastQuality.allCases) { q in
                            Button {
                                if controller.state != .live {
                                    selectedQuality = q
                                }
                            } label: {
                                Text(q.rawValue)
                                    .font(.system(size: 11, weight: .bold))
                                    .foregroundColor(.white)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 9)
                                    .background(selectedQuality == q ? Color.blue : Color.white.opacity(0.1))
                                    .cornerRadius(9)
                            }
                        }
                    }
                }

                if !activeOrders.isEmpty {
                    Toggle(isOn: $syncAllActiveOrders) {
                        Text("진행 중 배차 \(activeOrders.count)건에 시청 링크 자동 연동")
                            .font(.caption.bold())
                            .foregroundColor(.white)
                    }
                    .tint(.green)

                    if !syncAllActiveOrders {
                        ForEach(activeOrders) { order in
                            Button {
                                selectedOrderId = order.id
                            } label: {
                                HStack {
                                    Text("\(selectedOrderId == order.id ? "✅" : "○") \(order.petName) · \(order.hospitalName)")
                                        .font(.caption)
                                        .foregroundColor(.white)
                                    Spacer()
                                }
                                .padding(8)
                                .background(selectedOrderId == order.id ? Color.blue.opacity(0.6) : Color.white.opacity(0.08))
                                .cornerRadius(8)
                            }
                        }
                    }
                }

                Button {
                    saveCurrentConfig()
                    hideKeyboard()
                    if controller.state == .live {
                        syncCloudLive(isLive: true)
                    }
                    showSettingsOverlay = false
                    flashToast("✅ 유튜브 바디캠 설정이 저장되었습니다.")
                } label: {
                    Text("저장 후 카메라로 돌아가기")
                        .font(.subheadline.bold())
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                        .background(Color.green)
                        .cornerRadius(12)
                }
            }
            .padding(16)
        }
        .frame(maxHeight: 540)
        .background(Color(red: 0.06, green: 0.09, blue: 0.16).opacity(0.96))
        .cornerRadius(18)
        .overlay(
            RoundedRectangle(cornerRadius: 18)
                .stroke(Color.white.opacity(0.18), lineWidth: 1)
        )
    }

    private var statusBadgeTitle: String {
        switch controller.state {
        case .live: return "🔴 LIVE · \(elapsedFormatted)"
        case .connecting: return "🟡 연결 중..."
        case .error: return "⚠️ 연결 오류"
        case .idle: return "⚪ 대기 중"
        }
    }

    private var statusBadgeColor: Color {
        switch controller.state {
        case .live: return .red
        case .connecting: return .orange
        case .error: return Color(red: 0.5, green: 0.11, blue: 0.11)
        case .idle: return Color.gray.opacity(0.6)
        }
    }

    private var mainButtonTitle: String {
        switch controller.state {
        case .live: return "⏹ 유튜브 바디캠 송출 종료"
        case .connecting: return "⏳ 연결 취소"
        case .idle, .error: return "🔴 유튜브 바디캠 실시간 송출 시작"
        }
    }

    private func saveCurrentConfig() {
        YouTubeStreamHelper.saveGuardConfig(
            accountId: resolvedGuardDocId,
            config: YouTubeStreamHelper.GuardStreamConfig(
                ingestUrl: ingestUrl,
                streamKey: streamKey,
                watchUrl: watchUrl
            )
        )
    }

    private func syncCloudLive(isLive: Bool) {
        let trimmedWatch = watchUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        FirebaseSyncService.shared.syncBodycamLiveStatus(
            orderIds: targetOrderIds,
            watchUrl: trimmedWatch,
            isLive: isLive,
            slot: slot,
            guardDocId: resolvedGuardDocId,
            guardName: guardName,
            carPlate: carPlate,
            lat: liveLat,
            lng: liveLng
        )
        if !targetOrderIds.isEmpty {
            if isLive && !trimmedWatch.isEmpty {
                onSyncedWatchUrl(targetOrderIds, trimmedWatch)
            } else if !isLive {
                onSyncedWatchUrl(targetOrderIds, "")
            }
        }
    }

    private func handleStartBroadcast() {
        saveCurrentConfig()
        let config = YouTubeStreamHelper.GuardStreamConfig(
            ingestUrl: ingestUrl,
            streamKey: streamKey,
            watchUrl: watchUrl
        )
        guard let split = config.splitConnectionAndKey() else {
            showSettingsOverlay = true
            flashToast("유튜브 스트림 키를 먼저 입력해 주세요.")
            return
        }
        controller.startBroadcast(
            serverUrl: split.serverUrl,
            streamKey: split.publishKey,
            quality: selectedQuality
        ) { isLive in
            syncCloudLive(isLive: isLive)
            if isLive {
                if watchUrl.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    flashToast("⚠️ 송출 시작됨 · 보호자 시청용 유튜브 링크를 [⚙️ 키/링크 설정]에 입력해 주세요!")
                } else {
                    flashToast("🔴 유튜브 바디캠 실시간 송출이 시작되었습니다!")
                }
            }
        }
    }

    private func flashToast(_ msg: String) {
        withAnimation { toastMessage = msg }
        DispatchQueue.main.asyncAfter(deadline: .now() + 2.5) {
            withAnimation {
                if toastMessage == msg { toastMessage = nil }
            }
        }
    }

    private func hideKeyboard() {
        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
    }
}
