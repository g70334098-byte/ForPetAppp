import SwiftUI
import WebKit
import UIKit

/// Android `guard_map.html` + Leaflet + Google 한국어 정밀 지적도 타일 100% 동일 엔진 (iOS WKWebView 브리지)
struct BaldongLeafletMapView: UIViewRepresentable {
    enum FilterMode: String {
        case all = "all"
        case guardOnly = "guard"
        case hospitalOnly = "hosp"
    }

    var bookedHospitalName: String? = nil
    var homeLat: Double? = nil
    var homeLng: Double? = nil
    var homeAddress: String = ""
    var guardLat: Double? = nil
    var guardLng: Double? = nil
    var centerLat: Double = 35.1576
    var centerLng: Double = 129.0591
    var zoomLevel: Int = 13
    var filterMode: FilterMode = .all
    var showFilterBar: Bool = true

    func makeCoordinator() -> Coordinator {
        Coordinator(parent: self)
    }

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.allowsInlineMediaPlayback = true

        let webView = WKWebView(frame: .zero, configuration: config)
        webView.navigationDelegate = context.coordinator
        webView.isOpaque = true
        webView.backgroundColor = UIColor(red: 226/255, green: 232/255, blue: 240/255, alpha: 1.0)
        webView.scrollView.isScrollEnabled = false
        webView.scrollView.bounces = false
        webView.scrollView.contentInsetAdjustmentBehavior = .never

        context.coordinator.webView = webView

        if let htmlURL = Bundle.main.url(forResource: "guard_map", withExtension: "html") {
            webView.loadFileURL(htmlURL, allowingReadAccessTo: htmlURL.deletingLastPathComponent())
        } else {
            let fallbackHTML = """
            <!DOCTYPE html><html lang="ko"><head><meta charset="utf-8"/>
            <meta name="viewport" content="width=device-width,initial-scale=1.0"/></head>
            <body style="margin:0;display:flex;align-items:center;justify-content:center;height:100vh;background:#f8fafc;font-family:-apple-system,sans-serif;color:#475569;text-align:center;padding:20px;">
            <div>🗺️ 지도 리소스(guard_map.html)를 불러오는 중 문제가 발생했습니다.<br/>Xcode에서 Clean Build Folder 후 다시 실행해 주세요.</div>
            </body></html>
            """
            webView.loadHTMLString(fallbackHTML, baseURL: nil)
        }
        return webView
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {
        context.coordinator.parent = self
        if context.coordinator.isPageLoaded {
            context.coordinator.applyUpdates(isInitial: false)
        }
    }

    static func dismantleUIView(_ uiView: WKWebView, coordinator: Coordinator) {
        uiView.stopLoading()
        uiView.navigationDelegate = nil
        coordinator.webView = nil
    }

    final class Coordinator: NSObject, WKNavigationDelegate {
        var parent: BaldongLeafletMapView
        weak var webView: WKWebView?
        var isPageLoaded: Bool = false

        private var lastBookedHospital: String?
        private var lastGuardLat: Double?
        private var lastGuardLng: Double?
        private var lastHomeLat: Double?
        private var lastHomeLng: Double?
        private var lastCenterLat: Double?
        private var lastCenterLng: Double?
        private var lastZoom: Int?
        private var lastFilterMode: FilterMode?

        init(parent: BaldongLeafletMapView) {
            self.parent = parent
        }

        func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
            isPageLoaded = true
            let resizeHook = """
            (function(){
              if (typeof initMapEngine === 'function') { initMapEngine(); }
              if (!window.__baldongIosResizeBound) {
                window.__baldongIosResizeBound = true;
                window.addEventListener('resize', function(){
                  if (typeof map !== 'undefined' && map) {
                    var el = document.getElementById('map');
                    if (el) {
                      el.style.width = window.innerWidth + 'px';
                      el.style.height = window.innerHeight + 'px';
                    }
                    map.invalidateSize(true);
                  }
                });
              }
            })();
            """
            webView.evaluateJavaScript(resizeHook, completionHandler: nil)

            DispatchQueue.main.asyncAfter(deadline: .now() + 0.18) { [weak self] in
                self?.applyUpdates(isInitial: true)
            }
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.65) { [weak self] in
                self?.webView?.evaluateJavaScript(
                    "if (typeof map !== 'undefined' && map) { var el = document.getElementById('map'); if (el) { el.style.width = window.innerWidth + 'px'; el.style.height = window.innerHeight + 'px'; } map.invalidateSize(true); }",
                    completionHandler: nil
                )
            }
        }

        func applyUpdates(isInitial: Bool) {
            guard let webView = webView else { return }
            var jsParts: [String] = []

            if isInitial {
                if !parent.showFilterBar {
                    jsParts.append("var fb = document.querySelector('.map-filter-bar'); if (fb) { fb.style.display = 'none'; }")
                }
            }

            if isInitial || parent.bookedHospitalName != lastBookedHospital {
                lastBookedHospital = parent.bookedHospitalName
                if let hosp = parent.bookedHospitalName, !hosp.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    let safe = Self.escapeJS(hosp)
                    jsParts.append("if (typeof setBookedHospital === 'function') { setBookedHospital('\(safe)'); }")
                }
            }

            if let hLat = parent.homeLat, let hLng = parent.homeLng, hLat > 1.0, hLng > 1.0 {
                if isInitial || hLat != lastHomeLat || hLng != lastHomeLng {
                    lastHomeLat = hLat
                    lastHomeLng = hLng
                    let safeAddr = Self.escapeJS(parent.homeAddress.isEmpty ? "자택 픽업 요청 장소" : parent.homeAddress)
                    jsParts.append("if (typeof setUserHomeLocation === 'function') { setUserHomeLocation(\(hLat), \(hLng), '\(safeAddr)'); }")
                }
            }

            if let gLat = parent.guardLat, let gLng = parent.guardLng, gLat > 1.0, gLng > 1.0 {
                if isInitial || gLat != lastGuardLat || gLng != lastGuardLng {
                    lastGuardLat = gLat
                    lastGuardLng = gLng
                    jsParts.append("if (typeof updateCarGps === 'function') { updateCarGps(\(gLat), \(gLng)); }")
                }
            }

            if isInitial || parent.filterMode != lastFilterMode {
                lastFilterMode = parent.filterMode
                jsParts.append("if (typeof filterMapMarkers === 'function') { filterMapMarkers('\(parent.filterMode.rawValue)'); }")
            }

            if isInitial || parent.centerLat != lastCenterLat || parent.centerLng != lastCenterLng || parent.zoomLevel != lastZoom {
                lastCenterLat = parent.centerLat
                lastCenterLng = parent.centerLng
                lastZoom = parent.zoomLevel
                if parent.centerLat > 1.0 && parent.centerLng > 1.0 {
                    jsParts.append("if (typeof setMapCenter === 'function') { setMapCenter(\(parent.centerLat), \(parent.centerLng), \(parent.zoomLevel)); }")
                }
            }

            if isInitial {
                jsParts.append("if (typeof map !== 'undefined' && map) { map.invalidateSize(true); }")
            }

            guard !jsParts.isEmpty else { return }
            let script = jsParts.joined(separator: "\n")
            webView.evaluateJavaScript(script, completionHandler: nil)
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
            let scheme = (url.scheme ?? "").lowercased()
            if scheme == "file" || scheme == "about" {
                decisionHandler(.allow)
                return
            }

            // 전화 걸기 (tel:)
            if scheme == "tel" {
                UIApplication.shared.open(url)
                decisionHandler(.cancel)
                return
            }

            // 내비게이션 딥링크 (tmap://, kakaomap://, nmap://) -> 미설치 시 Apple 지도 길찾기 폴백
            if scheme == "tmap" || scheme == "kakaomap" || scheme == "nmap" {
                if UIApplication.shared.canOpenURL(url) {
                    UIApplication.shared.open(url)
                } else {
                    let items = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems ?? []
                    let latVal = items.first(where: { $0.name == "goaly" || $0.name == "dlat" })?.value
                    let lngVal = items.first(where: { $0.name == "goalx" || $0.name == "dlng" })?.value
                    let query = items.first(where: {
                        $0.name == "goalname" || $0.name == "dname" || $0.name == "name" || $0.name == "q"
                    })?.value ?? "부산 동물병원"
                    let enc = query.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? ""
                    let fallbackStr: String
                    if let lat = latVal, let lng = lngVal, !lat.isEmpty, !lng.isEmpty {
                        fallbackStr = "https://maps.apple.com/?daddr=\(lat),\(lng)&q=\(enc)&dirflg=d"
                    } else {
                        fallbackStr = "https://maps.apple.com/?q=\(enc)"
                    }
                    if let appleMaps = URL(string: fallbackStr) {
                        UIApplication.shared.open(appleMaps)
                    }
                }
                decisionHandler(.cancel)
                return
            }

            decisionHandler(.allow)
        }

        func webViewWebContentProcessDidTerminate(_ webView: WKWebView) {
            DispatchQueue.main.async {
                webView.reload()
            }
        }

        private static func escapeJS(_ raw: String) -> String {
            raw
                .replacingOccurrences(of: "\\", with: "\\\\")
                .replacingOccurrences(of: "'", with: "\\'")
                .replacingOccurrences(of: "\n", with: " ")
                .replacingOccurrences(of: "\r", with: " ")
        }
    }
}
