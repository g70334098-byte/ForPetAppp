import SwiftUI
import UIKit

enum BaldongTheme {
    // 🐾 발자국동행 시그니처 웜 베이지 & 소프트 테마 컬러 (Android Color.kt 100% 동일)
    static let background = Color(hex: 0xEFE5D5)
    static let surface = Color(hex: 0xFFFFFF)
    static let border = Color(hex: 0xDFD4C2)
    static let warmBrown = Color(hex: 0xB08968)
    static let textPrimary = Color(hex: 0x0F172A)
    static let textSecondary = Color(hex: 0x64748B)
    static let textBody = Color(hex: 0x334155)

    // 브랜드 액센트 컬러 (Android Home/MyPage/Booking 100% 일치)
    static let accentSky = Color(hex: 0x0284C7)
    static let accentSkyDark = Color(hex: 0x0369A1)
    static let accentTeal = Color(hex: 0x0D9488)
    static let accentTealLight = Color(hex: 0x14B8A6)
    static let accentTealDark = Color(hex: 0x0F766E)
    static let accentMint = Color(hex: 0x2DD4BF)
    static let accentOrange = Color(hex: 0xEA580C)
    static let accentAmber = Color(hex: 0xD97706)
    static let accentAmberDark = Color(hex: 0x92400E)
    static let accentGreen = Color(hex: 0x059669)
    static let accentGreenDark = Color(hex: 0x15803D)
    static let accentRed = Color(hex: 0xDC2626)
    static let accentRedDark = Color(hex: 0x991B1B)
    static let accentSlate = Color(hex: 0x475569)

    // 소프트 배경 틴트
    static let softSkyBg = Color(hex: 0xF0F9FF)
    static let softSkyBorder = Color(hex: 0xBAE6FD)
    static let softAmberBg = Color(hex: 0xFFFBEB)
    static let softAmberBorder = Color(hex: 0xFDE68A)
    static let softOrangeBg = Color(hex: 0xFFF7ED)
    static let softRedBg = Color(hex: 0xFEF2F2)
    static let softRedBorder = Color(hex: 0xFECDD3)
    static let softGreenBg = Color(hex: 0xF0FDF4)
    static let softGreenBorder = Color(hex: 0xBBF7D0)
    static let softSlateBg = Color(hex: 0xF1F5F9)
    static let softSlateBorder = Color(hex: 0xCBD5E1)
    static let softCardBg = Color(hex: 0xF8FAFC)

    private static let numberFormatterLock = NSLock()
    private static let decimalFormatter: NumberFormatter = {
        let f = NumberFormatter()
        f.numberStyle = .decimal
        f.locale = Locale(identifier: "ko_KR")
        return f
    }()

    static func formatNumber(_ amount: Int) -> String {
        numberFormatterLock.lock()
        defer { numberFormatterLock.unlock() }
        return decimalFormatter.string(from: NSNumber(value: amount)) ?? "\(amount)"
    }

    static func formatWon(_ amount: Int) -> String {
        "\(formatNumber(amount))원"
    }

    static func formatPoints(_ amount: Int) -> String {
        "\(formatNumber(amount))P"
    }
}

/// 앱 전역 스레드 세이프 DateFormatter 캐시 (렌더링/스크롤 중 반복 생성 방지)
enum BaldongDateFormatters {
    private static let lock = NSLock()
    private static let koLocale = Locale(identifier: "ko_KR")

    private static func make(_ format: String) -> DateFormatter {
        let f = DateFormatter()
        f.locale = koLocale
        f.dateFormat = format
        return f
    }

    private static let dotYMDFmt = make("yyyy.MM.dd")
    private static let dashYMDFmt = make("yyyy-MM-dd")
    private static let slashYMDFmt = make("yyyy/MM/dd")
    private static let koreanYMDFmt = make("yyyy년 MM월 dd일")
    private static let compactTimestampFmt = make("yyyyMMddHHmmss")
    private static let timeHMFmt = make("HH:mm")
    private static let timeHMSFmt = make("HH:mm:ss")
    private static let monthDayWeekdayFmt = make("M/d(E)")
    private static let fullDateWeekdayFmt = make("yyyy-MM-dd (E)")

    static func dotYMD(_ date: Date = Date()) -> String {
        lock.lock(); defer { lock.unlock() }
        return dotYMDFmt.string(from: date)
    }

    static func dashYMD(_ date: Date = Date()) -> String {
        lock.lock(); defer { lock.unlock() }
        return dashYMDFmt.string(from: date)
    }

    static func koreanYMD(_ date: Date = Date()) -> String {
        lock.lock(); defer { lock.unlock() }
        return koreanYMDFmt.string(from: date)
    }

    static func compactTimestamp(_ date: Date = Date()) -> String {
        lock.lock(); defer { lock.unlock() }
        return compactTimestampFmt.string(from: date)
    }

    static func timeHM(_ date: Date = Date()) -> String {
        lock.lock(); defer { lock.unlock() }
        return timeHMFmt.string(from: date)
    }

    static func timeHMS(_ date: Date = Date()) -> String {
        lock.lock(); defer { lock.unlock() }
        return timeHMSFmt.string(from: date)
    }

    static func monthDayWeekday(_ date: Date) -> String {
        lock.lock(); defer { lock.unlock() }
        return monthDayWeekdayFmt.string(from: date)
    }

    static func fullDateWeekday(_ date: Date) -> String {
        lock.lock(); defer { lock.unlock() }
        return fullDateWeekdayFmt.string(from: date)
    }

    static func parseYMD(_ raw: String) -> Date? {
        lock.lock(); defer { lock.unlock() }
        if let d = dashYMDFmt.date(from: raw) { return d }
        if let d = dotYMDFmt.date(from: raw) { return d }
        if let d = slashYMDFmt.date(from: raw) { return d }
        return nil
    }
}

extension Color {
    init(hex: UInt32, alpha: Double = 1.0) {
        let r = Double((hex >> 16) & 0xFF) / 255.0
        let g = Double((hex >> 8) & 0xFF) / 255.0
        let b = Double(hex & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: alpha)
    }
}

struct BaldongCardModifier: ViewModifier {
    var borderColor: Color = BaldongTheme.warmBrown
    var cornerRadius: CGFloat = 16
    var paddingAmount: CGFloat = 14

    func body(content: Content) -> some View {
        let shape = RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
        content
            .padding(paddingAmount)
            .background(
                shape
                    .fill(BaldongTheme.surface)
                    .shadow(color: Color.black.opacity(0.04), radius: 4, x: 0, y: 2)
            )
            .overlay(
                shape
                    .stroke(borderColor, lineWidth: 1)
            )
    }
}

extension View {
    func baldongCard(
        borderColor: Color = BaldongTheme.warmBrown,
        cornerRadius: CGFloat = 16,
        padding: CGFloat = 14
    ) -> some View {
        modifier(BaldongCardModifier(borderColor: borderColor, cornerRadius: cornerRadius, paddingAmount: padding))
    }
}

/// 앱 대표 원형 로고 (Android AdaptiveAppIcon 100% 동일)
struct BaldongLogoView: View {
    var size: CGFloat = 32

    var body: some View {
        Group {
            if UIImage(named: "BaldongLogo") != nil {
                Image("BaldongLogo")
                    .resizable()
                    .scaledToFill()
            } else {
                ZStack {
                    Circle().fill(BaldongTheme.softOrangeBg)
                    Text("🐾")
                        .font(.system(size: size * 0.5))
                }
                .overlay(Circle().stroke(BaldongTheme.accentOrange, lineWidth: 1.5))
            }
        }
        .frame(width: size, height: size)
        .clipShape(Circle())
    }
}

/// 전화 걸기 헬퍼
enum PhoneDialHelper {
    static func dial(_ rawPhone: String) {
        let firstPhone = rawPhone.components(separatedBy: "/").first ?? rawPhone
        let digits = firstPhone.filter { $0.isNumber }
        guard digits.count >= 8, let url = URL(string: "tel://\(digits)") else { return }
        UIApplication.shared.open(url)
    }

    static func openMail(to email: String, subject: String, body: String) {
        let encSubject = subject.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? ""
        let encBody = body.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? ""
        if let url = URL(string: "mailto:\(email)?subject=\(encSubject)&body=\(encBody)") {
            UIApplication.shared.open(url)
        }
    }
}

/// 전 기종 키보드 닫기 헬퍼 (특히 Return 키가 없는 phonePad / numberPad / decimalPad 대응)
enum BaldongKeyboardHelper {
    static func dismiss() {
        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
    }
}

extension View {
    func baldongKeyboardDoneToolbar() -> some View {
        self.toolbar {
            ToolbarItemGroup(placement: .keyboard) {
                Spacer()
                Button("완료") {
                    BaldongKeyboardHelper.dismiss()
                }
                .font(.system(size: 14, weight: .bold))
                .foregroundColor(BaldongTheme.accentSky)
            }
        }
    }
}
