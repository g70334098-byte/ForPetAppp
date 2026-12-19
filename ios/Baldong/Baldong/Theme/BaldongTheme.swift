import SwiftUI

enum BaldongTheme {
    // 발자국동행 시그니처 웜 베이지 테마 (Android Color.kt 100% 동일)
    static let background = Color(hex: 0xEFE5D5)
    static let surface = Color(hex: 0xFFFFFF)
    static let border = Color(hex: 0xDFD4C2)
    static let warmBrown = Color(hex: 0xB08968)
    static let textPrimary = Color(hex: 0x0F172A)
    static let textSecondary = Color(hex: 0x64748B)
    static let accentOrange = Color(hex: 0xEA580C)
    static let accentSky = Color(hex: 0x0284C7)
    static let accentGreen = Color(hex: 0x16A34A)
    static let accentRed = Color(hex: 0xDC2626)
    static let softOrangeBg = Color(hex: 0xFFF7ED)
    static let softSkyBg = Color(hex: 0xF0F9FF)

    static func formatWon(_ amount: Int) -> String {
        let f = NumberFormatter()
        f.numberStyle = .decimal
        f.locale = Locale(identifier: "ko_KR")
        return "\(f.string(from: NSNumber(value: amount)) ?? "\(amount)")원"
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
    var borderColor: Color = BaldongTheme.border
    var cornerRadius: CGFloat = 16

    func body(content: Content) -> some View {
        content
            .padding(14)
            .background(BaldongTheme.surface)
            .cornerRadius(cornerRadius)
            .overlay(
                RoundedRectangle(cornerRadius: cornerRadius)
                    .stroke(borderColor, lineWidth: 1)
            )
            .shadow(color: Color.black.opacity(0.04), radius: 6, x: 0, y: 2)
    }
}

extension View {
    func baldongCard(borderColor: Color = BaldongTheme.border, cornerRadius: CGFloat = 16) -> some View {
        modifier(BaldongCardModifier(borderColor: borderColor, cornerRadius: cornerRadius))
    }
}
