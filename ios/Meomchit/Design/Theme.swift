import SwiftUI

/// 디자인 캔버스의 색 토큰
enum Palette {
    static let fg = Color(hex: 0x1A1C20)
    static let fgSecondary = Color(hex: 0x555D6D)
    static let fgTertiary = Color(hex: 0x6B717C)
    static let sky = Color(hex: 0x4FD6F8)
    static let skyPressed = Color(hex: 0x2CC7EE)
    static let skyText = Color(hex: 0x007AA3)
    static let selectedBg = Color(hex: 0xEFFBFF)
    static let skyCard = Color(hex: 0xE3F8FE)
    static let skyCardText = Color(hex: 0x00678A)
    static let control = Color(hex: 0x0A8FB3)
    static let neutralCta = Color(hex: 0x2A3038)
    static let neutralCtaPressed = Color(hex: 0x14181D)
    static let gray50 = Color(hex: 0xF7F8F9)
    static let gray100 = Color(hex: 0xF3F4F5)
    static let weakPressed = Color(hex: 0xE4E6E9)
    static let line = Color(hex: 0xEEEFF1)
    static let disabled = Color(hex: 0xD1D3D8)
    static let disabledFg = Color(hex: 0x8A8F98)
    /// 되돌릴 수 없는 동작과 오류에만 써요.
    static let critical = Color(hex: 0xFA342C)
    static let criticalWeakBg = Color(hex: 0xFDF1EF)
    static let criticalWeakPressed = Color(hex: 0xF8E1DE)
    static let criticalWeakFg = Color(hex: 0xB8261D)
    static let skyGradient = LinearGradient(colors: [Color(hex: 0xC6F2FF), Color(hex: 0xE8FAFF), .white], startPoint: .top, endPoint: .bottom)
}

extension Color {
    init(hex: UInt32) {
        self.init(red: Double(hex >> 16 & 0xFF) / 255, green: Double(hex >> 8 & 0xFF) / 255, blue: Double(hex & 0xFF) / 255)
    }
}

extension Font {
    /// 기기의 글자 크기 설정을 따라 커져요.
    static func pretendard(_ size: CGFloat, _ weight: Font.Weight = .regular) -> Font {
        let name = switch weight {
        case .bold: "Pretendard-Bold"
        case .semibold: "Pretendard-SemiBold"
        case .medium: "Pretendard-Medium"
        default: "Pretendard-Regular"
        }
        return .custom(name, size: size, relativeTo: .body)
    }
}
