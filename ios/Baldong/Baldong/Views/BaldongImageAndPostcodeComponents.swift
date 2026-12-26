import SwiftUI
import PhotosUI
import UIKit
import WebKit

// MARK: - 이미지 압축·Base64 인코딩/디코딩 엔진 (Firestore 150KB 채팅·1MB 오더 제한 준수)
enum BaldongImageCodec {
    private static let cache: NSCache<NSString, UIImage> = {
        let c = NSCache<NSString, UIImage>()
        c.countLimit = 80
        c.totalCostLimit = 40 * 1024 * 1024
        return c
    }()

    /// UIImage -> data:image/jpeg;base64,... (크기/용량 자동 최적화)
    static func encodeToDataUri(
        _ image: UIImage,
        maxDimension: CGFloat = 900,
        maxCharLength: Int = 110_000
    ) -> String? {
        var current = resizedImage(image, maxDimension: maxDimension)
        let qualities: [CGFloat] = [0.76, 0.62, 0.48, 0.36, 0.25, 0.16]

        for _ in 0..<3 {
            for q in qualities {
                if let jpeg = current.jpegData(compressionQuality: q) {
                    let prefix = "data:image/jpeg;base64,"
                    let b64 = jpeg.base64EncodedString()
                    if prefix.count + b64.count <= maxCharLength {
                        return prefix + b64
                    }
                }
            }
            let nextMax = max(240, max(current.size.width, current.size.height) * 0.65)
            current = resizedImage(current, maxDimension: nextMax)
        }

        if let jpeg = current.jpegData(compressionQuality: 0.15) {
            return "data:image/jpeg;base64," + jpeg.base64EncodedString()
        }
        return nil
    }

    static func encodeDataToDataUri(
        _ data: Data,
        maxDimension: CGFloat = 900,
        maxCharLength: Int = 110_000
    ) -> String? {
        guard let image = UIImage(data: data) else { return nil }
        return encodeToDataUri(image, maxDimension: maxDimension, maxCharLength: maxCharLength)
    }

    static func fastTrim(_ raw: String) -> String {
        guard let first = raw.first, let last = raw.last else { return "" }
        if !first.isWhitespace && !first.isNewline && !last.isWhitespace && !last.isNewline {
            return raw
        }
        return raw.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    static func isRemoteURL(_ uri: String) -> Bool {
        uri.hasPrefix("http://") || uri.hasPrefix("https://")
    }

    private static func makeCacheKey(for trimmed: String) -> NSString {
        NSString(string: "\(trimmed.count)_\(trimmed.prefix(48))_\(trimmed.suffix(24))")
    }

    static func cachedImage(for raw: String) -> UIImage? {
        let trimmed = fastTrim(raw)
        guard !trimmed.isEmpty, !isRemoteURL(trimmed) else { return nil }
        return cache.object(forKey: makeCacheKey(for: trimmed))
    }

    static func decodeImage(from raw: String) -> UIImage? {
        let trimmed = fastTrim(raw)
        guard !trimmed.isEmpty, !isRemoteURL(trimmed) else { return nil }

        let cacheKey = makeCacheKey(for: trimmed)
        if let cached = cache.object(forKey: cacheKey) {
            return cached
        }

        let base64Part: String
        if let commaIdx = trimmed.firstIndex(of: ","), trimmed.hasPrefix("data:") {
            base64Part = String(trimmed[trimmed.index(after: commaIdx)...])
        } else {
            base64Part = trimmed
        }

        guard let data = Data(base64Encoded: base64Part, options: [.ignoreUnknownCharacters]),
              let rawImg = UIImage(data: data) else {
            return nil
        }
        let upright = (rawImg.imageOrientation == .up) ? rawImg : normalizedUprightImage(rawImg, maxDimension: max(rawImg.size.width, rawImg.size.height))
        let img = upright.preparingForDisplay() ?? upright
        let pixelCost = Int(img.size.width * img.size.height * img.scale * img.scale * 4)
        cache.setObject(img, forKey: cacheKey, cost: max(pixelCost, 1))
        return img
    }

    static func decodeImageAsync(from raw: String) async -> UIImage? {
        if let cached = cachedImage(for: raw) {
            return cached
        }
        return await Task.detached(priority: .userInitiated) {
            decodeImage(from: raw)
        }.value
    }

    private static func resizedImage(_ image: UIImage, maxDimension: CGFloat) -> UIImage {
        normalizedUprightImage(image, maxDimension: maxDimension)
    }

    /// 🔄 UIImage.imageOrientation(.right/.left/.down 등)을 픽셀 버퍼 자체에 정방향(.up)으로 렌더링하여 90° 회전 방지
    private static func normalizedUprightImage(_ image: UIImage, maxDimension: CGFloat) -> UIImage {
        let width = image.size.width
        let height = image.size.height
        let longest = max(width, height)
        guard longest > 0 else { return image }
        if image.imageOrientation == .up && longest <= maxDimension {
            return image
        }

        let scale = longest > maxDimension ? (maxDimension / longest) : 1.0
        let targetSize = CGSize(
            width: max(1, floor(width * scale)),
            height: max(1, floor(height * scale))
        )
        let format = UIGraphicsImageRendererFormat.default()
        format.scale = 1.0
        let renderer = UIGraphicsImageRenderer(size: targetSize, format: format)
        return renderer.image { _ in
            image.draw(in: CGRect(origin: .zero, size: targetSize))
        }
    }
}

// MARK: - Base64 / HTTPS 클라우드 이미지 공통 뷰 (비동기 디코딩 + 탭 시 전체화면 확대)
struct BaldongCloudImageView: View {
    let uri: String
    var contentMode: ContentMode = .fill
    var cornerRadius: CGFloat = 10
    var allowFullscreen: Bool = true

    @State private var showFullscreen = false
    @State private var decodedImage: UIImage? = nil
    @State private var decodeFailed: Bool = false

    private var cleanUri: String {
        BaldongImageCodec.fastTrim(uri)
    }

    var body: some View {
        let trimmed = cleanUri
        let resolvedImage = decodedImage ?? BaldongImageCodec.cachedImage(for: trimmed)

        Group {
            if let img = resolvedImage {
                Image(uiImage: img)
                    .resizable()
                    .aspectRatio(contentMode: contentMode)
            } else if BaldongImageCodec.isRemoteURL(trimmed),
                      let url = URL(string: trimmed) {
                AsyncImage(url: url) { phase in
                    switch phase {
                    case .success(let image):
                        image
                            .resizable()
                            .aspectRatio(contentMode: contentMode)
                    case .failure:
                        placeholderView(text: "이미지 로드 실패")
                    default:
                        ZStack {
                            BaldongTheme.softSlateBg
                            ProgressView()
                        }
                    }
                }
            } else if !trimmed.isEmpty && !decodeFailed {
                ZStack {
                    BaldongTheme.softSlateBg
                    ProgressView()
                        .scaleEffect(0.8)
                }
            } else {
                placeholderView(text: "사진 없음")
            }
        }
        .task(id: uri) {
            let current = BaldongImageCodec.fastTrim(uri)
            guard !current.isEmpty, !BaldongImageCodec.isRemoteURL(current) else {
                decodedImage = nil
                decodeFailed = false
                return
            }
            if let cached = BaldongImageCodec.cachedImage(for: current) {
                decodedImage = cached
                decodeFailed = false
                return
            }
            decodedImage = nil
            decodeFailed = false
            let result = await BaldongImageCodec.decodeImageAsync(from: current)
            guard !Task.isCancelled else { return }
            decodedImage = result
            decodeFailed = (result == nil)
        }
        .clipShape(RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
        .contentShape(Rectangle())
        .onTapGesture {
            if allowFullscreen && !trimmed.isEmpty {
                showFullscreen = true
            }
        }
        .sheet(isPresented: $showFullscreen) {
            FullscreenImageViewerSheet(uri: trimmed)
        }
    }

    private func placeholderView(text: String) -> some View {
        ZStack {
            BaldongTheme.softSlateBg
            VStack(spacing: 4) {
                Image(systemName: "photo")
                    .foregroundColor(BaldongTheme.textSecondary)
                Text(text)
                    .font(.caption2)
                    .foregroundColor(BaldongTheme.textSecondary)
            }
        }
    }
}

private struct FullscreenImageViewerSheet: View {
    @Environment(\.dismiss) private var dismiss
    let uri: String
    @State private var scale: CGFloat = 1.0
    @State private var decodedImage: UIImage? = nil

    var body: some View {
        let resolvedImage = decodedImage ?? BaldongImageCodec.cachedImage(for: uri)
        NavigationStack {
            ZStack {
                Color.black.ignoresSafeArea()
                if let img = resolvedImage {
                    Image(uiImage: img)
                        .resizable()
                        .scaledToFit()
                        .scaleEffect(scale)
                        .gesture(
                            MagnificationGesture()
                                .onChanged { value in
                                    scale = min(max(1.0, value), 4.0)
                                }
                        )
                        .onTapGesture(count: 2) {
                            withAnimation { scale = scale > 1.2 ? 1.0 : 2.2 }
                        }
                } else if BaldongImageCodec.isRemoteURL(uri), let url = URL(string: uri) {
                    AsyncImage(url: url) { phase in
                        if let img = phase.image {
                            img.resizable().scaledToFit()
                        } else {
                            ProgressView().tint(.white)
                        }
                    }
                } else {
                    ProgressView().tint(.white)
                }
            }
            .task(id: uri) {
                if !BaldongImageCodec.isRemoteURL(uri) {
                    decodedImage = await BaldongImageCodec.decodeImageAsync(from: uri)
                }
            }
            .navigationTitle("사진 크게 보기")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                        .foregroundColor(.white)
                }
            }
        }
    }
}

// MARK: - 카메라 촬영 래퍼 (UIImagePickerController)
struct CameraImagePicker: UIViewControllerRepresentable {
    let onImageCaptured: (UIImage) -> Void
    @Environment(\.dismiss) private var dismiss

    func makeCoordinator() -> Coordinator {
        Coordinator(parent: self)
    }

    func makeUIViewController(context: Context) -> UIImagePickerController {
        let picker = UIImagePickerController()
        picker.sourceType = UIImagePickerController.isSourceTypeAvailable(.camera) ? .camera : .photoLibrary
        picker.allowsEditing = false
        picker.delegate = context.coordinator
        return picker
    }

    func updateUIViewController(_ uiViewController: UIImagePickerController, context: Context) {}

    final class Coordinator: NSObject, UINavigationControllerDelegate, UIImagePickerControllerDelegate {
        let parent: CameraImagePicker
        init(parent: CameraImagePicker) { self.parent = parent }

        func imagePickerController(
            _ picker: UIImagePickerController,
            didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]
        ) {
            if let img = (info[.editedImage] ?? info[.originalImage]) as? UIImage {
                parent.onImageCaptured(img)
            }
            parent.dismiss()
        }

        func imagePickerControllerDidCancel(_ picker: UIImagePickerController) {
            parent.dismiss()
        }
    }
}

// MARK: - 갤러리 + 카메라 통합 사진 선택 버튼 (iOS 16 PhotosUI)
struct BaldongPhotoPickerButton: View {
    let title: String
    var maxDimension: CGFloat = 900
    var maxCharLength: Int = 110_000
    var showCameraButton: Bool = true
    var tintColor: Color = BaldongTheme.accentSky
    let onImagePicked: (String) -> Void

    @State private var selectedItem: PhotosPickerItem? = nil
    @State private var showCameraSheet = false
    @State private var isProcessing = false

    var body: some View {
        HStack(spacing: 6) {
            PhotosPicker(selection: $selectedItem, matching: .images, photoLibrary: .shared()) {
                HStack(spacing: 5) {
                    if isProcessing {
                        ProgressView()
                            .scaleEffect(0.75)
                    } else {
                        Image(systemName: "photo.on.rectangle.angled")
                            .font(.caption.bold())
                    }
                    Text(title)
                        .font(.caption.bold())
                }
                .foregroundColor(tintColor)
                .padding(.horizontal, 10)
                .padding(.vertical, 7)
                .background(tintColor.opacity(0.10))
                .cornerRadius(8)
                .overlay(RoundedRectangle(cornerRadius: 8).stroke(tintColor.opacity(0.35), lineWidth: 1))
            }
            .onChange(of: selectedItem) { newItem in
                guard let newItem else { return }
                let maxDim = maxDimension
                let maxLen = maxCharLength
                isProcessing = true
                Task {
                    defer {
                        Task { @MainActor in
                            isProcessing = false
                            selectedItem = nil
                        }
                    }
                    if let data = try? await newItem.loadTransferable(type: Data.self) {
                        let dataUri = await Task.detached(priority: .userInitiated) {
                            BaldongImageCodec.encodeDataToDataUri(
                                data,
                                maxDimension: maxDim,
                                maxCharLength: maxLen
                            )
                        }.value
                        if let dataUri {
                            await MainActor.run {
                                onImagePicked(dataUri)
                            }
                        }
                    }
                }
            }

            if showCameraButton && UIImagePickerController.isSourceTypeAvailable(.camera) {
                Button {
                    showCameraSheet = true
                } label: {
                    HStack(spacing: 4) {
                        Image(systemName: "camera.fill")
                            .font(.caption.bold())
                        Text("촬영")
                            .font(.caption.bold())
                    }
                    .foregroundColor(BaldongTheme.accentTeal)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 7)
                    .background(BaldongTheme.softGreenBg)
                    .cornerRadius(8)
                    .overlay(RoundedRectangle(cornerRadius: 8).stroke(BaldongTheme.softGreenBorder, lineWidth: 1))
                }
                .sheet(isPresented: $showCameraSheet) {
                    CameraImagePicker { captured in
                        let maxDim = maxDimension
                        let maxLen = maxCharLength
                        isProcessing = true
                        Task.detached(priority: .userInitiated) {
                            let uri = BaldongImageCodec.encodeToDataUri(
                                captured,
                                maxDimension: maxDim,
                                maxCharLength: maxLen
                            )
                            await MainActor.run {
                                isProcessing = false
                                if let uri {
                                    onImagePicked(uri)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// MARK: - 우편번호 검색 시트 (WKWebView)
struct PostalCodeSearchSheet: View {
    @Environment(\.dismiss) private var dismiss
    let onAddressSelected: (_ zonecode: String, _ fullAddress: String) -> Void

    @State private var isLoading = true
    @State private var loadError: String? = nil
    @State private var reloadToken = UUID()

    var body: some View {
        NavigationStack {
            ZStack {
                PostalCodeWebView(
                    reloadToken: reloadToken,
                    onAddressSelected: { zonecode, address in
                        onAddressSelected(zonecode, address)
                        dismiss()
                    },
                    onLoadingChanged: { loading in
                        isLoading = loading
                    },
                    onError: { err in
                        loadError = err
                        isLoading = false
                    }
                )
                .ignoresSafeArea(edges: .bottom)

                if isLoading {
                    VStack(spacing: 10) {
                        ProgressView()
                            .scaleEffect(1.1)
                        Text("우편번호 검색창을 불러오는 중...")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)
                    }
                    .padding(18)
                    .background(Color.white.opacity(0.95))
                    .cornerRadius(12)
                    .shadow(radius: 4)
                }

                if let err = loadError {
                    VStack(spacing: 12) {
                        Text("주소 검색창을 불러오지 못했습니다.")
                            .font(.subheadline.bold())
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text(err)
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)
                            .multilineTextAlignment(.center)
                        Button("다시 불러오기") {
                            loadError = nil
                            isLoading = true
                            reloadToken = UUID()
                        }
                        .font(.subheadline.bold())
                        .padding(.horizontal, 16)
                        .padding(.vertical, 9)
                        .background(BaldongTheme.accentSky)
                        .foregroundColor(.white)
                        .cornerRadius(10)
                    }
                    .padding(20)
                    .background(Color.white)
                    .cornerRadius(14)
                    .shadow(radius: 6)
                    .padding(24)
                }
            }
            .navigationTitle("우편번호 검색")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("닫기") { dismiss() }
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("새로고침") {
                        loadError = nil
                        isLoading = true
                        reloadToken = UUID()
                    }
                    .font(.caption.bold())
                }
            }
        }
    }
}

private struct PostalCodeWebView: UIViewRepresentable {
    let reloadToken: UUID
    let onAddressSelected: (String, String) -> Void
    let onLoadingChanged: (Bool) -> Void
    let onError: (String) -> Void

    private static let handlerName = "BaldongPostcodeBridge"

    func makeCoordinator() -> Coordinator {
        Coordinator(
            onAddressSelected: onAddressSelected,
            onLoadingChanged: onLoadingChanged,
            onError: onError
        )
    }

    func makeUIView(context: Context) -> WKWebView {
        let controller = WKUserContentController()
        controller.add(context.coordinator, name: Self.handlerName)

        let config = WKWebViewConfiguration()
        config.userContentController = controller
        config.defaultWebpagePreferences.allowsContentJavaScript = true

        let webView = WKWebView(frame: .zero, configuration: config)
        webView.navigationDelegate = context.coordinator
        webView.scrollView.bounces = true
        webView.backgroundColor = .white
        context.coordinator.lastReloadToken = reloadToken
        loadPostcodeHTML(into: webView)
        return webView
    }

    func updateUIView(_ webView: WKWebView, context: Context) {
        if context.coordinator.lastReloadToken != reloadToken {
            context.coordinator.lastReloadToken = reloadToken
            loadPostcodeHTML(into: webView)
        }
    }

    static func dismantleUIView(_ uiView: WKWebView, coordinator: Coordinator) {
        uiView.stopLoading()
        uiView.configuration.userContentController.removeScriptMessageHandler(forName: handlerName)
        uiView.navigationDelegate = nil
    }

    private func loadPostcodeHTML(into webView: WKWebView) {
        let html = """
        <!DOCTYPE html>
        <html lang="ko">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width,initial-scale=1.0,maximum-scale=1.0,user-scalable=no" />
          <style>
            html, body, #wrap { margin: 0; padding: 0; width: 100%; height: 100%; background: #ffffff; overflow: hidden; }
          </style>
          <script src="https://t1.kakaocdn.net/mapjsapi/bundle/postcode/prod/postcode.v2.js"></script>
        </head>
        <body>
          <div id="wrap"></div>
          <script>
            function initPostcode() {
              var container = document.getElementById('wrap');
              var PostcodeCtor = (window.kakao && window.kakao.Postcode) ? window.kakao.Postcode : ((window.daum && window.daum.Postcode) ? window.daum.Postcode : null);
              if (!PostcodeCtor) {
                if (window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.BaldongPostcodeBridge) {
                  window.webkit.messageHandlers.BaldongPostcodeBridge.postMessage({ error: "우편번호 스크립트를 불러오지 못했습니다. 네트워크 연결을 확인해 주세요." });
                }
                return;
              }
              new PostcodeCtor({
                oncomplete: function(data) {
                  var addr = data.userSelectedType === 'R' ? data.roadAddress : data.jibunAddress;
                  var extra = '';
                  if (data.userSelectedType === 'R') {
                    if (data.bname !== '' && /[동|로|가]$/g.test(data.bname)) {
                      extra += data.bname;
                    }
                    if (data.buildingName !== '' && data.apartment === 'Y') {
                      extra += (extra !== '' ? ', ' + data.buildingName : data.buildingName);
                    }
                    if (extra !== '') {
                      addr += ' (' + extra + ')';
                    }
                  }
                  if (window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.BaldongPostcodeBridge) {
                    window.webkit.messageHandlers.BaldongPostcodeBridge.postMessage({
                      zonecode: data.zonecode || '',
                      address: addr || data.address || ''
                    });
                  }
                },
                width: '100%',
                height: '100%'
              }).embed(container, { autoClose: false });
            }
            window.addEventListener('load', initPostcode);
          </script>
        </body>
        </html>
        """
        webView.loadHTMLString(html, baseURL: URL(string: "https://postcode.map.kakao.com/"))
    }

    final class Coordinator: NSObject, WKScriptMessageHandler, WKNavigationDelegate {
        let onAddressSelected: (String, String) -> Void
        let onLoadingChanged: (Bool) -> Void
        let onError: (String) -> Void
        var lastReloadToken: UUID?

        init(
            onAddressSelected: @escaping (String, String) -> Void,
            onLoadingChanged: @escaping (Bool) -> Void,
            onError: @escaping (String) -> Void
        ) {
            self.onAddressSelected = onAddressSelected
            self.onLoadingChanged = onLoadingChanged
            self.onError = onError
        }

        func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
            guard let body = message.body as? [String: Any] else { return }
            if let err = body["error"] as? String {
                DispatchQueue.main.async { self.onError(err) }
                return
            }
            let zonecode = (body["zonecode"] as? String) ?? ""
            let address = (body["address"] as? String) ?? ""
            guard !address.isEmpty else { return }
            DispatchQueue.main.async {
                self.onAddressSelected(zonecode, address)
            }
        }

        func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
            DispatchQueue.main.async { self.onLoadingChanged(false) }
        }

        func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
            DispatchQueue.main.async { self.onError(error.localizedDescription) }
        }

        func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
            DispatchQueue.main.async { self.onError(error.localizedDescription) }
        }

        func webView(
            _ webView: WKWebView,
            decidePolicyFor navigationAction: WKNavigationAction,
            decisionHandler: @escaping (WKNavigationActionPolicy) -> Void
        ) {
            guard let url = navigationAction.request.url else {
                decisionHandler(.cancel)
                return
            }
            let scheme = (url.scheme ?? "").lowercased()
            if scheme == "about" {
                decisionHandler(.allow)
                return
            }
            let host = (url.host ?? "").lowercased()
            let allowed = scheme == "https" && (
                host == "postcode.map.kakao.com" ||
                host.hasSuffix(".kakao.com") ||
                host.hasSuffix(".daum.net") ||
                host.hasSuffix(".kakaocdn.net")
            )
            decisionHandler(allowed ? .allow : .cancel)
        }

        func webViewWebContentProcessDidTerminate(_ webView: WKWebView) {
            DispatchQueue.main.async {
                webView.reload()
            }
        }
    }
}
