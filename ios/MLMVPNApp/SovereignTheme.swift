import SwiftUI

public enum SovereignTheme {
    // Parseh v4.1 HarmonyOS Ceramic-Glass Palette (Midnight Sapphire, Turquoise & Saffron Gold)
    public static let velvetBgTop = Color(red: 0.04, green: 0.08, blue: 0.14)
    public static let velvetBgMid = Color(red: 0.05, green: 0.13, blue: 0.20)
    public static let velvetBgBot = Color(red: 0.03, green: 0.05, blue: 0.10)

    public static let amberGlow = Color(red: 0.96, green: 0.69, blue: 0.29)
    public static let roseGold = Color(red: 0.00, green: 0.90, blue: 0.85)
    public static let harmonyBlue = Color(red: 0.04, green: 0.35, blue: 0.97)
    public static let amethyst = Color(red: 0.70, green: 0.50, blue: 0.92)
    public static let champagne = Color(red: 0.96, green: 0.85, blue: 0.62)
    public static let emeraldConnected = Color(red: 0.20, green: 0.83, blue: 0.60)

    public static let glassCard = Color(red: 0.10, green: 0.16, blue: 0.25).opacity(0.84)
    public static let glassBorder = Color.white.opacity(0.18)

    public static var velvetGradient: LinearGradient {
        LinearGradient(
            colors: [velvetBgTop, velvetBgMid, velvetBgBot],
            startPoint: .topLeading,
            endPoint: .bottomTrailing
        )
    }

    public static var heroCardGradient: LinearGradient {
        LinearGradient(
            colors: [
                Color(red: 0.10, green: 0.16, blue: 0.26).opacity(0.92),
                Color(red: 0.05, green: 0.10, blue: 0.18).opacity(0.95)
            ],
            startPoint: .topLeading,
            endPoint: .bottomTrailing
        )
    }

    public static var connectedGradient: LinearGradient {
        LinearGradient(
            colors: [
                Color(red: 0.04, green: 0.28, blue: 0.30),
                Color(red: 0.05, green: 0.14, blue: 0.22)
            ],
            startPoint: .topLeading,
            endPoint: .bottomTrailing
        )
    }

    public static var topLitBorder: LinearGradient {
        LinearGradient(
            colors: [Color.white.opacity(0.24), Color.white.opacity(0.06)],
            startPoint: .topLeading,
            endPoint: .bottomTrailing
        )
    }
}

public struct VelvetGlassCard<Content: View>: View {
    let active: Bool
    let cornerRadius: CGFloat
    let content: Content

    public init(active: Bool = false, cornerRadius: CGFloat = 26, @ViewBuilder content: () -> Content) {
        self.active = active
        self.cornerRadius = cornerRadius
        self.content = content()
    }

    public var body: some View {
        content
            .padding(16)
            .background(
                RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                    .fill(active ? SovereignTheme.connectedGradient : SovereignTheme.heroCardGradient)
            )
            .overlay(
                RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                    .strokeBorder(
                        active
                            ? LinearGradient(colors: [SovereignTheme.roseGold.opacity(0.85), SovereignTheme.amberGlow.opacity(0.45)], startPoint: .topLeading, endPoint: .bottomTrailing)
                            : SovereignTheme.topLitBorder,
                        lineWidth: active ? 1.3 : 0.9
                    )
            )
    }
}

public struct SovereignOrbButton: View {
    let isConnected: Bool
    let isConnecting: Bool
    let title: String
    let subtitle: String
    let action: () -> Void

    @State private var pulse = false

    public var body: some View {
        Button(action: action) {
            ZStack {
                Circle()
                    .fill(
                        RadialGradient(
                            colors: [
                                (isConnected ? SovereignTheme.roseGold : SovereignTheme.amberGlow).opacity(pulse ? 0.34 : 0.14),
                                .clear
                            ],
                            center: .center,
                            startRadius: 12,
                            endRadius: 46
                        )
                    )
                    .frame(width: 82, height: 82)
                    .scaleEffect(pulse ? 1.08 : 0.94)

                Circle()
                    .fill(isConnected ? SovereignTheme.connectedGradient : SovereignTheme.heroCardGradient)
                    .frame(width: 64, height: 64)
                    .overlay(
                        Circle()
                            .strokeBorder(
                                (isConnected ? SovereignTheme.roseGold : SovereignTheme.amberGlow).opacity(0.78),
                                lineWidth: 2
                            )
                    )

                if isConnecting {
                    ProgressView()
                        .tint(SovereignTheme.roseGold)
                } else {
                    Image(systemName: isConnected ? "shield.checkered" : "power")
                        .font(.system(size: 24, weight: .bold))
                        .foregroundStyle(isConnected ? SovereignTheme.roseGold : SovereignTheme.amberGlow)
                }
            }
        }
        .buttonStyle(.plain)
        .onAppear {
            withAnimation(.easeInOut(duration: 2.0).repeatForever(autoreverses: true)) {
                pulse = true
            }
        }
    }
}
