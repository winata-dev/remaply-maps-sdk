import RemaplyCore
import SwiftUI

/// Colours that match the map: route blue, destination red, navigation green.
enum MapColors {
    static let route = Color(red: 0x1A / 255, green: 0x73 / 255, blue: 0xE8 / 255)
    static let destination = Color(red: 0xD9 / 255, green: 0x30 / 255, blue: 0x25 / 255)
    static let navigationBanner = Color(red: 0x2A / 255, green: 0x5B / 255, blue: 0x45 / 255)
    static let navigationBannerDark = Color(red: 0x21 / 255, green: 0x4A / 255, blue: 0x38 / 255)
    static let eta = Color(red: 0x25 / 255, green: 0x6B / 255, blue: 0x47 / 255)
    static let exit = Color(red: 0xC5 / 255, green: 0x22 / 255, blue: 0x1F / 255)
    static let exitBackground = Color(red: 0xFC / 255, green: 0xE8 / 255, blue: 0xE6 / 255)
}

extension Maneuver {
    /// SF Symbol for the maneuver icon.
    var symbol: String {
        switch self {
        case .depart: return "location.north.fill"
        case .arrive: return "flag.checkered"
        case .slightRight, .keepRight, .rampRight: return "arrow.up.right"
        case .right: return "arrow.turn.up.right"
        case .sharpRight: return "arrow.down.right"
        case .uturn: return "arrow.uturn.down"
        case .sharpLeft: return "arrow.down.left"
        case .left: return "arrow.turn.up.left"
        case .slightLeft, .keepLeft, .rampLeft: return "arrow.up.left"
        case .merge: return "arrow.merge"
        case .roundabout: return "arrow.triangle.turn.up.right.circle"
        case .ferry: return "ferry.fill"
        default: return "arrow.up"
        }
    }
}

enum Fmt {
    static func distance(_ meters: Double) -> String { Format.shared.distance(meters: meters) }
    static func duration(_ seconds: Double) -> String { Format.shared.duration(seconds: seconds) }
    static func maneuverDistance(_ meters: Double) -> String { Format.shared.maneuverDistance(meters: meters) }
}

extension View {
    /// A bottom sheet's background: rounded at the top, reaching down behind the home indicator.
    func sheetBackground() -> some View {
        background {
            UnevenRoundedRectangle(topLeadingRadius: 20, topTrailingRadius: 20)
                .fill(Color(.systemBackground))
                .shadow(color: .black.opacity(0.18), radius: 8, y: -2)
                .ignoresSafeArea(edges: .bottom)
        }
    }
}
