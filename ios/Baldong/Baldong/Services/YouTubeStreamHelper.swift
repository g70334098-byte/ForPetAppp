import Foundation

/// 📹 YouTube RTMPS 바디캠 URL 정규화, 임베드 HTML 생성(Error 153 방지) 및 가드 기기 로컬 스트림 키 보관 헬퍼 (Android 1:1)
///
/// 보안 원칙:
/// - YouTube Stream Key(비밀키)는 절대 Firestore에 올리지 않고 가드 아이폰 로컬 UserDefaults에만 보관합니다.
/// - 시청용 YouTube URL(일부 공개 링크 또는 채널 Live URL)만 Firestore orders / guard_live 에 동기화합니다.
enum YouTubeStreamHelper {

    static let defaultIngestURL = "rtmps://a.rtmps.youtube.com/live2"
    static let embedBaseOrigin = "https://baldong.com"

    private static let ingestPrefix = "baldong_rtmps_ingest_"
    private static let streamKeyPrefix = "baldong_rtmps_stream_key_"
    private static let watchUrlPrefix = "baldong_youtube_watch_url_"

    struct GuardStreamConfig: Equatable {
        var ingestUrl: String = YouTubeStreamHelper.defaultIngestURL
        var streamKey: String = ""
        var watchUrl: String = ""

        /// HaishinKit 1.9.x는 connect(serverURL)와 publish(streamKey)를 분리해서 전달해야 합니다.
        func splitConnectionAndKey() -> (serverUrl: String, publishKey: String)? {
            let trimmedKey = streamKey.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !trimmedKey.isEmpty else { return nil }

            // 사용자가 전체 rtmps://.../live2/key 를 스트림 키 칸에 붙여넣은 경우도 자동 분리
            if trimmedKey.lowercased().hasPrefix("rtmp://") || trimmedKey.lowercased().hasPrefix("rtmps://") {
                if let lastSlash = trimmedKey.lastIndex(of: "/") {
                    let base = String(trimmedKey[..<lastSlash])
                    let key = String(trimmedKey[trimmedKey.index(after: lastSlash)...])
                    if !base.isEmpty && !key.isEmpty {
                        return (base, key)
                    }
                }
                return nil
            }

            var cleanBase = ingestUrl.trimmingCharacters(in: .whitespacesAndNewlines)
            while cleanBase.hasSuffix("/") {
                cleanBase.removeLast()
            }
            if cleanBase.isEmpty {
                cleanBase = YouTubeStreamHelper.defaultIngestURL
            }
            let cleanKey = trimmedKey.hasPrefix("/") ? String(trimmedKey.dropFirst()) : trimmedKey
            guard !cleanKey.isEmpty else { return nil }
            return (cleanBase, cleanKey)
        }
    }

    enum StreamSourceKind {
        case youtubeVideo
        case youtubeChannelLive
        case twitchChannel
        case directWebUrl
        case none
    }

    struct ResolvedStreamPlayback: Equatable {
        let kind: StreamSourceKind
        let embedUrl: String
        let externalWatchUrl: String
        let displayLabel: String
    }

    private static func safeAccountSuffix(_ accountId: String) -> String {
        let lower = accountId.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let allowed = lower.map { ($0.isLetter || $0.isNumber || $0 == "_") ? $0 : "_" }
        let joined = String(allowed)
        return joined.isEmpty ? "guard1" : joined
    }

    static func loadGuardConfig(accountId: String) -> GuardStreamConfig {
        let defaults = UserDefaults.standard
        let suffix = safeAccountSuffix(accountId)
        let savedIngest = defaults.string(forKey: ingestPrefix + suffix) ?? ""
        let ingest = savedIngest.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? defaultIngestURL
            : savedIngest
        let key = defaults.string(forKey: streamKeyPrefix + suffix) ?? ""
        let watch = defaults.string(forKey: watchUrlPrefix + suffix) ?? ""
        return GuardStreamConfig(ingestUrl: ingest, streamKey: key, watchUrl: watch)
    }

    static func saveGuardConfig(accountId: String, config: GuardStreamConfig) {
        let defaults = UserDefaults.standard
        let suffix = safeAccountSuffix(accountId)
        let cleanIngest = config.ingestUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        defaults.set(cleanIngest.isEmpty ? defaultIngestURL : cleanIngest, forKey: ingestPrefix + suffix)
        defaults.set(config.streamKey.trimmingCharacters(in: .whitespacesAndNewlines), forKey: streamKeyPrefix + suffix)
        defaults.set(config.watchUrl.trimmingCharacters(in: .whitespacesAndNewlines), forKey: watchUrlPrefix + suffix)
    }

    static func resolvePlayback(_ rawInput: String?) -> ResolvedStreamPlayback {
        let raw = (rawInput ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        guard !raw.isEmpty else {
            return ResolvedStreamPlayback(
                kind: .none,
                embedUrl: "",
                externalWatchUrl: "",
                displayLabel: "YouTube 바디캠 송출 대기 중"
            )
        }

        // 1) YouTube Channel ID
        let encodedOrigin = percentEncodeQueryValue(embedBaseOrigin)
        if let channelId = extractYouTubeChannelId(raw) {
            return ResolvedStreamPlayback(
                kind: .youtubeChannelLive,
                embedUrl: "https://www.youtube.com/embed/live_stream?channel=\(channelId)&autoplay=1&mute=1&playsinline=1&fs=1&rel=0&modestbranding=1&enablejsapi=1&origin=\(encodedOrigin)",
                externalWatchUrl: "https://www.youtube.com/channel/\(channelId)/live",
                displayLabel: "YouTube 실시간 채널 라이브"
            )
        }

        // 2) YouTube Video / Live ID
        if let videoId = extractYouTubeVideoId(raw) {
            return ResolvedStreamPlayback(
                kind: .youtubeVideo,
                embedUrl: "https://www.youtube.com/embed/\(videoId)?autoplay=1&mute=1&playsinline=1&fs=1&rel=0&modestbranding=1&enablejsapi=1&origin=\(encodedOrigin)",
                externalWatchUrl: "https://www.youtube.com/watch?v=\(videoId)",
                displayLabel: "YouTube 바디캠 라이브"
            )
        }

        // 3) 레거시 Twitch URL 하위 호환
        if let twitchChannel = firstRegexGroup(pattern: "(?:twitch\\.tv/|channel=)([A-Za-z0-9_]{3,32})", in: raw) {
            return ResolvedStreamPlayback(
                kind: .twitchChannel,
                embedUrl: "https://player.twitch.tv/?channel=\(twitchChannel)&parent=baldong.com&muted=false&autoplay=true",
                externalWatchUrl: "https://www.twitch.tv/\(twitchChannel)",
                displayLabel: "Twitch 바디캠 (\(twitchChannel))"
            )
        }

        // 4) 일반 HTTPS URL
        if raw.lowercased().hasPrefix("https://") || raw.lowercased().hasPrefix("http://") {
            return ResolvedStreamPlayback(
                kind: .directWebUrl,
                embedUrl: raw,
                externalWatchUrl: raw,
                displayLabel: "실시간 바디캠 스트림"
            )
        }

        return ResolvedStreamPlayback(
            kind: .none,
            embedUrl: "",
            externalWatchUrl: "",
            displayLabel: "YouTube 바디캠 송출 대기 중"
        )
    }

    static func extractYouTubeChannelId(_ input: String) -> String? {
        let trimmed = input.trimmingCharacters(in: .whitespacesAndNewlines)
        if matchesFullRegex(pattern: "^UC[A-Za-z0-9_-]{18,32}$", in: trimmed) {
            return trimmed
        }
        if let ch = firstRegexGroup(pattern: "youtube\\.com/channel/(UC[A-Za-z0-9_-]{18,32})", in: trimmed) {
            return ch
        }
        if let ch = firstRegexGroup(pattern: "[?&]channel=(UC[A-Za-z0-9_-]{18,32})", in: trimmed) {
            return ch
        }
        return nil
    }

    static func extractYouTubeVideoId(_ input: String) -> String? {
        let trimmed = input.trimmingCharacters(in: .whitespacesAndNewlines)
        if matchesFullRegex(pattern: "^[A-Za-z0-9_-]{11}$", in: trimmed) {
            return trimmed
        }
        return firstRegexGroup(
            pattern: "(?:youtube\\.com/watch\\?(?:[^\\s#]*&)?v=|youtu\\.be/|youtube\\.com/live/|youtube\\.com/embed/|youtube\\.com/shorts/|studio\\.youtube\\.com/video/)([A-Za-z0-9_-]{11})",
            in: trimmed
        )
    }

    private static func percentEncodeQueryValue(_ value: String) -> String {
        var allowed = CharacterSet.alphanumerics
        allowed.insert(charactersIn: "-._~")
        return value.addingPercentEncoding(withAllowedCharacters: allowed) ?? value
    }

    /// WKWebView YouTube Error 153(Referer 누락) 방지용 임베드 HTML
    static func buildEmbedIframeHTML(embedUrl: String) -> String {
        let safeUrl = embedUrl
            .replacingOccurrences(of: "\"", with: "&quot;")
            .replacingOccurrences(of: "<", with: "&lt;")
            .replacingOccurrences(of: ">", with: "&gt;")
        return """
        <!DOCTYPE html>
        <html lang="ko">
        <head>
          <meta charset="UTF-8">
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
          <meta name="referrer" content="strict-origin-when-cross-origin">
          <style>
            * { margin: 0; padding: 0; box-sizing: border-box; }
            html, body { position: fixed; inset: 0; width: 100vw; height: 100vh; background: #000000; overflow: hidden; }
            iframe {
              position: fixed;
              inset: 0;
              width: 100%;
              height: 100%;
              border: 0;
              display: block;
              background: #000000;
            }
          </style>
        </head>
        <body>
          <iframe
            id="baldong-yt-player"
            src="\(safeUrl)"
            frameborder="0"
            referrerpolicy="strict-origin-when-cross-origin"
            allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share; fullscreen"
            allowfullscreen>
          </iframe>
        </body>
        </html>
        """
    }

    private static func matchesFullRegex(pattern: String, in text: String) -> Bool {
        guard let regex = try? NSRegularExpression(pattern: pattern, options: []) else { return false }
        let range = NSRange(text.startIndex..<text.endIndex, in: text)
        return regex.firstMatch(in: text, options: [], range: range) != nil
    }

    private static func firstRegexGroup(pattern: String, in text: String) -> String? {
        guard let regex = try? NSRegularExpression(pattern: pattern, options: [.caseInsensitive]) else { return nil }
        let range = NSRange(text.startIndex..<text.endIndex, in: text)
        guard let match = regex.firstMatch(in: text, options: [], range: range),
              match.numberOfRanges > 1,
              let groupRange = Range(match.range(at: 1), in: text) else {
            return nil
        }
        return String(text[groupRange])
    }
}
