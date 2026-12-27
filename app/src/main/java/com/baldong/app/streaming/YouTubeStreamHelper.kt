package com.baldong.app.streaming

import android.content.Context

/**
 * 📹 유튜브 RTMPS 바디캠 URL 파싱, 임베드 HTML 생성(Error 153 방지),
 *    및 가드 기기 로컬 전용 스트림 키 보관 유틸리티
 *
 * 보안 원칙:
 * - YouTube Stream Key(비밀키)는 절대 Firestore에 올리지 않고 가드 기기 로컬 SharedPreferences에만 저장합니다.
 * - 시청용 YouTube URL(일부 공개 링크 또는 채널 Live URL)만 Firestore orders / guard_live 에 동기화합니다.
 */
object YouTubeStreamHelper {

    const val DEFAULT_YOUTUBE_RTMPS_INGEST = "rtmps://a.rtmps.youtube.com/live2"
    const val EMBED_BASE_ORIGIN = "https://baldong.com"

    private const val PREFS_NAME = "BaldongGuardBodycamPrefs"
    private const val KEY_INGEST_PREFIX = "rtmps_ingest_"
    private const val KEY_STREAM_KEY_PREFIX = "rtmps_stream_key_"
    private const val KEY_WATCH_URL_PREFIX = "youtube_watch_url_"

    data class GuardStreamConfig(
        val ingestUrl: String = DEFAULT_YOUTUBE_RTMPS_INGEST,
        val streamKey: String = "",
        val watchUrl: String = ""
    ) {
        /** RootEncoder startStream()에 넘길 최종 RTMPS 전체 주소 */
        fun buildFullRtmpsUrl(): String {
            val cleanBase = ingestUrl.trim().trimEnd('/').ifBlank { DEFAULT_YOUTUBE_RTMPS_INGEST }
            val cleanKey = streamKey.trim().trimStart('/')
            if (cleanKey.isBlank()) return ""
            return if (cleanKey.startsWith("rtmp://", ignoreCase = true) ||
                cleanKey.startsWith("rtmps://", ignoreCase = true)
            ) {
                cleanKey
            } else {
                "$cleanBase/$cleanKey"
            }
        }
    }

    enum class StreamSourceKind {
        YOUTUBE_VIDEO,
        YOUTUBE_CHANNEL_LIVE,
        TWITCH_CHANNEL,
        DIRECT_WEB_URL,
        NONE
    }

    data class ResolvedStreamPlayback(
        val kind: StreamSourceKind,
        val embedUrl: String,
        val externalWatchUrl: String,
        val displayLabel: String
    )

    private fun safeAccountKey(accountId: String): String {
        val cleaned = accountId.trim().lowercase().replace(Regex("[^a-z0-9_]+"), "_")
        return cleaned.ifBlank { "guard1" }
    }

    fun loadGuardConfig(context: Context, accountId: String): GuardStreamConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val suffix = safeAccountKey(accountId)
        val ingest = prefs.getString(KEY_INGEST_PREFIX + suffix, DEFAULT_YOUTUBE_RTMPS_INGEST)
            ?.ifBlank { DEFAULT_YOUTUBE_RTMPS_INGEST }
            ?: DEFAULT_YOUTUBE_RTMPS_INGEST
        val streamKey = prefs.getString(KEY_STREAM_KEY_PREFIX + suffix, "") ?: ""
        val watchUrl = prefs.getString(KEY_WATCH_URL_PREFIX + suffix, "") ?: ""
        return GuardStreamConfig(
            ingestUrl = ingest,
            streamKey = streamKey,
            watchUrl = watchUrl
        )
    }

    fun saveGuardConfig(context: Context, accountId: String, config: GuardStreamConfig) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val suffix = safeAccountKey(accountId)
        prefs.edit()
            .putString(KEY_INGEST_PREFIX + suffix, config.ingestUrl.trim().ifBlank { DEFAULT_YOUTUBE_RTMPS_INGEST })
            .putString(KEY_STREAM_KEY_PREFIX + suffix, config.streamKey.trim())
            .putString(KEY_WATCH_URL_PREFIX + suffix, config.watchUrl.trim())
            .apply()
    }

    /**
     * 어떤 형태의 YouTube 주소/ID가 들어와도 임베드 주소 + 외부 앱 열기 주소로 정확히 정규화
     * 지원 형식:
     * - https://www.youtube.com/watch?v=VIDEO_ID
     * - https://youtu.be/VIDEO_ID
     * - https://www.youtube.com/live/VIDEO_ID
     * - https://www.youtube.com/embed/VIDEO_ID
     * - https://www.youtube.com/shorts/VIDEO_ID
     * - https://www.youtube.com/channel/UCxxxx...(/live)
     * - https://www.youtube.com/embed/live_stream?channel=UCxxxx...
     * - 11자리 Video ID 직접 입력 / UC로 시작하는 Channel ID 직접 입력
     * - 레거시 Twitch URL 또는 채널명 폴백
     */
    fun resolvePlayback(rawInput: String?, legacyTwitchFallback: String? = null): ResolvedStreamPlayback {
        val raw = rawInput?.trim().orEmpty()
        if (raw.isNotBlank()) {
            val encodedOrigin = try {
                java.net.URLEncoder.encode(EMBED_BASE_ORIGIN, "UTF-8")
            } catch (_: Exception) {
                EMBED_BASE_ORIGIN
            }
            // 1) YouTube Channel ID (?channel=UC... or /channel/UC... or raw UC...)
            val channelId = extractYouTubeChannelId(raw)
            if (channelId != null) {
                val embed = "https://www.youtube.com/embed/live_stream?channel=$channelId&autoplay=1&mute=1&playsinline=1&fs=1&rel=0&modestbranding=1&enablejsapi=1&origin=$encodedOrigin"
                val watch = "https://www.youtube.com/channel/$channelId/live"
                return ResolvedStreamPlayback(
                    kind = StreamSourceKind.YOUTUBE_CHANNEL_LIVE,
                    embedUrl = embed,
                    externalWatchUrl = watch,
                    displayLabel = "YouTube 실시간 채널 라이브"
                )
            }

            // 2) YouTube Video / Live ID
            val videoId = extractYouTubeVideoId(raw)
            if (videoId != null) {
                val embed = "https://www.youtube.com/embed/$videoId?autoplay=1&mute=1&playsinline=1&fs=1&rel=0&modestbranding=1&enablejsapi=1&origin=$encodedOrigin"
                val watch = "https://www.youtube.com/watch?v=$videoId"
                return ResolvedStreamPlayback(
                    kind = StreamSourceKind.YOUTUBE_VIDEO,
                    embedUrl = embed,
                    externalWatchUrl = watch,
                    displayLabel = "YouTube 바디캠 라이브"
                )
            }

            // 3) Twitch URL (하위 호환)
            val twitchMatch = Regex("(?:twitch\\.tv/|channel=)([A-Za-z0-9_]{3,32})", RegexOption.IGNORE_CASE).find(raw)
            if (twitchMatch != null) {
                val ch = twitchMatch.groupValues[1]
                return ResolvedStreamPlayback(
                    kind = StreamSourceKind.TWITCH_CHANNEL,
                    embedUrl = "https://player.twitch.tv/?channel=$ch&parent=baldong.com&muted=false&autoplay=true",
                    externalWatchUrl = "https://www.twitch.tv/$ch",
                    displayLabel = "Twitch 바디캠 ($ch)"
                )
            }

            // 4) 일반 HTTPS 스트림/웹 URL
            if (raw.startsWith("https://", ignoreCase = true) || raw.startsWith("http://", ignoreCase = true)) {
                return ResolvedStreamPlayback(
                    kind = StreamSourceKind.DIRECT_WEB_URL,
                    embedUrl = raw,
                    externalWatchUrl = raw,
                    displayLabel = "실시간 바디캠 스트림"
                )
            }
        }

        // URL이 아직 없는 경우 레거시 트위치 채널이 있으면 폴백, 아니면 NONE
        val fallbackChannel = legacyTwitchFallback?.trim().orEmpty()
        if (fallbackChannel.isNotBlank()) {
            return ResolvedStreamPlayback(
                kind = StreamSourceKind.TWITCH_CHANNEL,
                embedUrl = "https://player.twitch.tv/?channel=$fallbackChannel&parent=baldong.com&muted=false&autoplay=true",
                externalWatchUrl = "https://www.twitch.tv/$fallbackChannel",
                displayLabel = "바디캠 대기 채널 ($fallbackChannel)"
            )
        }

        return ResolvedStreamPlayback(
            kind = StreamSourceKind.NONE,
            embedUrl = "",
            externalWatchUrl = "",
            displayLabel = "바디캠 송출 준비 중"
        )
    }

    fun extractYouTubeChannelId(input: String): String? {
        val trimmed = input.trim()
        // Raw channel ID: UC + 20~30 chars
        if (Regex("^UC[A-Za-z0-9_-]{18,32}$").matches(trimmed)) {
            return trimmed
        }
        val patterns = listOf(
            Regex("youtube\\.com/channel/(UC[A-Za-z0-9_-]{18,32})", RegexOption.IGNORE_CASE),
            Regex("[?&]channel=(UC[A-Za-z0-9_-]{18,32})", RegexOption.IGNORE_CASE)
        )
        for (regex in patterns) {
            val match = regex.find(trimmed)
            if (match != null) return match.groupValues[1]
        }
        return null
    }

    fun extractYouTubeVideoId(input: String): String? {
        val trimmed = input.trim()
        // Raw 11-char video ID (no slashes/spaces/dots)
        if (Regex("^[A-Za-z0-9_-]{11}$").matches(trimmed)) {
            return trimmed
        }
        val patterns = listOf(
            Regex("(?:youtube\\.com/watch\\?(?:[^\\s#]*&)?v=|youtu\\.be/|youtube\\.com/live/|youtube\\.com/embed/|youtube\\.com/shorts/|studio\\.youtube\\.com/video/)([A-Za-z0-9_-]{11})", RegexOption.IGNORE_CASE)
        )
        for (regex in patterns) {
            val match = regex.find(trimmed)
            if (match != null) return match.groupValues[1]
        }
        return null
    }

    /**
     * WebView / WKWebView에서 YouTube Error 153(Referer 누락) 방지용 임베드 HTML
     * 반드시 loadDataWithBaseURL(EMBED_BASE_ORIGIN, html, "text/html", "UTF-8", null)로 로드해야 합니다.
     */
    fun buildEmbedIframeHtml(embedUrl: String): String {
        val safeUrl = embedUrl
            .replace("\"", "&quot;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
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
                src="$safeUrl"
                frameborder="0"
                referrerpolicy="strict-origin-when-cross-origin"
                allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share; fullscreen"
                allowfullscreen>
              </iframe>
            </body>
            </html>
        """.trimIndent()
    }
}
