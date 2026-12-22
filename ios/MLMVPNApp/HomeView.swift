import NetworkExtension
import SwiftUI
import UIKit

/// Authentic HarmonyOS 4 / NEXT Desktop OS Experience for Parseh iOS v4.1.
public struct HomeView: View {
    @ObservedObject var coordinator = SovereignCoordinator.shared
    @ObservedObject var tuner = AdaptiveIspTuner.shared

    @State private var showControlCenter = false
    @State private var expandedFolderTitle: String?
    @State private var expandedFolderEngines: [EngineKind] = []
    @State private var toastText: String?

    public init() {}

    public var body: some View {
        NavigationStack {
            ZStack {
                SovereignTheme.velvetGradient.ignoresSafeArea()

                ScrollView {
                    VStack(spacing: 14) {
                        headerBar
                        heroSuperDeviceCard
                        serviceSnippetRow
                        largeSmartFoldersGrid
                    }
                    .padding(.horizontal, 14)
                    .padding(.top, 8)
                    .padding(.bottom, 22)
                }

                if let msg = toastText {
                    VStack {
                        Spacer()
                        Text(msg)
                            .font(.caption.bold())
                            .foregroundStyle(.black)
                            .padding(.horizontal, 16)
                            .padding(.vertical, 9)
                            .background(SovereignTheme.roseGold, in: Capsule())
                            .padding(.bottom, 20)
                    }
                    .transition(.opacity)
                }
            }
            .navigationBarHidden(true)
            .sheet(isPresented: $showControlCenter) {
                HarmonyControlCenterSheet(
                    coordinator: coordinator,
                    tuner: tuner,
                    onCopy: { text in
                        UIPasteboard.general.string = text
                        flashToast("کپی شد: \(text)")
                    }
                )
            }
            .sheet(isPresented: Binding(
                get: { expandedFolderTitle != nil },
                set: { if !$0 { expandedFolderTitle = nil } }
            )) {
                HarmonyFolderSheet(
                    title: expandedFolderTitle ?? "",
                    engines: expandedFolderEngines,
                    tuner: tuner,
                    onCopy: { text in
                        UIPasteboard.general.string = text
                        flashToast("کپی شد: \(text)")
                    },
                    destination: { destinationView(for: $0) }
                )
            }
        }
    }

    private func flashToast(_ text: String) {
        withAnimation { toastText = text }
        DispatchQueue.main.asyncAfter(deadline: .now() + 2.2) {
            withAnimation { toastText = nil }
        }
    }

    private var statusLabel: String {
        switch coordinator.tunnelStatus {
        case .connected: return "متصل و ایمن"
        case .connecting: return "در حال اتصال..."
        case .disconnecting: return "در حال قطع..."
        default: return "پرسه OS • آماده اتصال"
        }
    }

    private var headerBar: some View {
        HStack(spacing: 10) {
            RoundedRectangle(cornerRadius: 13, style: .continuous)
                .fill(LinearGradient(colors: [SovereignTheme.roseGold, SovereignTheme.harmonyBlue], startPoint: .topLeading, endPoint: .bottomTrailing))
                .frame(width: 40, height: 40)
                .overlay(
                    Text("پ")
                        .font(.system(size: 20, weight: .black))
                        .foregroundStyle(.black)
                )

            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: 6) {
                    Text("پـرسـه")
                        .font(.system(size: 20, weight: .black, design: .rounded))
                        .foregroundStyle(.white)
                    Text("OS 4.1")
                        .font(.system(size: 10, weight: .bold))
                        .foregroundStyle(SovereignTheme.roseGold)
                        .padding(.horizontal, 7)
                        .padding(.vertical, 2)
                        .background(SovereignTheme.roseGold.opacity(0.18), in: Capsule())
                }
                Text(tuner.running ? "در حال بررسی بی‌صدای شبکه..." : "\(tuner.ispNameFa) • نگه دارید برای منو")
                    .font(.system(size: 10.5))
                    .foregroundStyle(Color.white.opacity(0.68))
                    .lineLimit(1)
            }

            Spacer()

            Button {
                showControlCenter = true
            } label: {
                Image(systemName: "slider.horizontal.3")
                    .font(.system(size: 16, weight: .bold))
                    .foregroundStyle(SovereignTheme.roseGold)
                    .frame(width: 38, height: 38)
                    .background(Color.white.opacity(0.09), in: RoundedRectangle(cornerRadius: 13, style: .continuous))
            }

            NavigationLink(destination: SovereignSyncView()) {
                Image(systemName: "arrow.triangle.2.circlepath")
                    .font(.system(size: 16, weight: .bold))
                    .foregroundStyle(SovereignTheme.amberGlow)
                    .frame(width: 38, height: 38)
                    .background(Color.white.opacity(0.09), in: RoundedRectangle(cornerRadius: 13, style: .continuous))
            }
        }
    }

    private var heroSuperDeviceCard: some View {
        VelvetGlassCard(active: coordinator.tunnelStatus == .connected, cornerRadius: 28) {
            VStack(spacing: 12) {
                HStack(spacing: 14) {
                    SovereignOrbButton(
                        isConnected: coordinator.tunnelStatus == .connected,
                        isConnecting: coordinator.tunnelStatus == .connecting,
                        title: statusLabel,
                        subtitle: coordinator.runMode.titleFa
                    ) {
                        Task { await coordinator.toggleTunnel() }
                    }

                    VStack(alignment: .leading, spacing: 4) {
                        Text(statusLabel)
                            .font(.system(size: 16, weight: .heavy))
                            .foregroundStyle(.white)
                        Text(coordinator.runMode == .cfBypassOnly
                             ? "فقط دامنه‌های سپر کلودفلر عبور می‌کنند"
                             : "تمام ترافیک با sing-box و ضدتحریم پیش‌فرض")
                            .font(.caption2)
                            .foregroundStyle(Color.white.opacity(0.72))
                            .lineLimit(2)
                        if !coordinator.statusMessage.isEmpty {
                            Text(coordinator.statusMessage)
                                .font(.caption2)
                                .foregroundStyle(SovereignTheme.amberGlow)
                                .lineLimit(1)
                        }
                    }
                    Spacer(minLength: 0)
                }

                // Silent Adaptive ISP / WARP Endpoint Bar (TCI / Mokhaberat optimized)
                Button {
                    showControlCenter = true
                } label: {
                    HStack(spacing: 8) {
                        Image(systemName: "waveform.path.ecg")
                            .foregroundStyle(tuner.isStrictIsp ? SovereignTheme.amberGlow : SovereignTheme.roseGold)
                            .font(.system(size: 15, weight: .bold))
                        VStack(alignment: .leading, spacing: 2) {
                            Text(tuner.bestWarpEndpoint.isEmpty
                                 ? tuner.ispNameFa
                                 : "\(tuner.ispNameFa) • WARP: \(tuner.bestWarpEndpoint) (\(tuner.bestWarpMs)ms)")
                                .font(.system(size: 11, weight: .bold))
                                .foregroundStyle(.white)
                                .lineLimit(1)
                            Text(tuner.recommendedTipFa)
                                .font(.system(size: 9.5))
                                .foregroundStyle(Color.white.opacity(0.65))
                                .lineLimit(1)
                        }
                        Spacer()
                        if tuner.running {
                            ProgressView().scaleEffect(0.75).tint(SovereignTheme.roseGold)
                        } else {
                            Image(systemName: "arrow.clockwise")
                                .font(.system(size: 12, weight: .bold))
                                .foregroundStyle(SovereignTheme.roseGold)
                        }
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 9)
                    .background(Color.white.opacity(0.07), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                }
                .buttonStyle(.plain)
            }
        }
    }

    private var serviceSnippetRow: some View {
        HStack(spacing: 10) {
            Button {
                coordinator.runMode = coordinator.runMode == .cfBypassOnly ? .fullVpn : .cfBypassOnly
                coordinator.persistAll()
            } label: {
                VelvetGlassCard(active: coordinator.runMode == .cfBypassOnly, cornerRadius: 24) {
                    VStack(alignment: .leading, spacing: 6) {
                        Image(systemName: "cloud.bolt.fill")
                            .font(.system(size: 20, weight: .bold))
                            .foregroundStyle(SovereignTheme.roseGold)
                        Text("سپر کلودفلر")
                            .font(.system(size: 13, weight: .heavy))
                            .foregroundStyle(.white)
                        Text(coordinator.runMode == .cfBypassOnly ? "فعال (بدون VPN)" : "لمس برای حالت فوری")
                            .font(.system(size: 10))
                            .foregroundStyle(Color.white.opacity(0.7))
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
            }
            .buttonStyle(.plain)

            Button {
                Task {
                    await tuner.runSilentTune(force: true)
                    if !tuner.bestWarpEndpoint.isEmpty {
                        UIPasteboard.general.string = tuner.bestWarpEndpoint
                        flashToast("بهترین اندپوینت: \(tuner.bestWarpEndpoint)")
                    }
                }
            } label: {
                VelvetGlassCard(active: tuner.isStrictIsp, cornerRadius: 24) {
                    VStack(alignment: .leading, spacing: 6) {
                        Image(systemName: "network.badge.shield.half.filled")
                            .font(.system(size: 20, weight: .bold))
                            .foregroundStyle(SovereignTheme.amberGlow)
                        Text("پایش بی‌صدای ISP")
                            .font(.system(size: 13, weight: .heavy))
                            .foregroundStyle(.white)
                        Text(tuner.bestWarpEndpoint.isEmpty ? "اسکن آی‌پی سالم" : tuner.bestWarpEndpoint)
                            .font(.system(size: 10, design: .monospaced))
                            .foregroundStyle(Color.white.opacity(0.72))
                            .lineLimit(1)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
            }
            .buttonStyle(.plain)
        }
    }

    private var largeSmartFoldersGrid: some View {
        let all = Array(EngineKind.allCases)
        let half = max(1, all.count / 2)
        let folder1 = Array(all.prefix(half))
        let folder2 = Array(all.dropFirst(half))

        return HStack(alignment: .top, spacing: 10) {
            HarmonyLargeFolder(
                title: "اتصال و شبکه‌های آزاد",
                accent: SovereignTheme.roseGold,
                engines: folder1,
                tuner: tuner,
                onExpand: {
                    expandedFolderTitle = "اتصال و شبکه‌های آزاد"
                    expandedFolderEngines = folder1
                },
                onCopy: { text in
                    UIPasteboard.general.string = text
                    flashToast("کپی شد: \(text)")
                },
                destination: { destinationView(for: $0) }
            )

            HarmonyLargeFolder(
                title: "ابزارها، کلودفلر و تونل‌ها",
                accent: SovereignTheme.amberGlow,
                engines: folder2,
                tuner: tuner,
                onExpand: {
                    expandedFolderTitle = "ابزارها، کلودفلر و تونل‌ها"
                    expandedFolderEngines = folder2
                },
                onCopy: { text in
                    UIPasteboard.general.string = text
                    flashToast("کپی شد: \(text)")
                },
                destination: { destinationView(for: $0) }
            )
        }
    }

    @ViewBuilder
    private func destinationView(for engine: EngineKind) -> some View {
        switch engine {
        case .cfBypass:
            CfBypassView()
        case .githubTunnel, .gst, .vodi, .tgproxy:
            CloudManagerView()
        default:
            EnginesHubView(selectedEngine: engine)
        }
    }
}

private struct HarmonyLargeFolder<Dest: View>: View {
    let title: String
    let accent: Color
    let engines: [EngineKind]
    @ObservedObject var tuner: AdaptiveIspTuner
    let onExpand: () -> Void
    let onCopy: (String) -> Void
    @ViewBuilder let destination: (EngineKind) -> Dest

    var body: some View {
        let preview = Array(engines.prefix(5))
        let extra = max(0, engines.count - 5)
        VStack(spacing: 8) {
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 6), count: 3), spacing: 8) {
                ForEach(preview) { engine in
                    NavigationLink(destination: destination(engine)) {
                        ZStack {
                            RoundedRectangle(cornerRadius: 12, style: .continuous)
                                .fill(accent.opacity(0.22))
                                .frame(height: 40)
                            Image(systemName: engine.symbolName)
                                .font(.system(size: 16, weight: .semibold))
                                .foregroundStyle(.white)
                        }
                    }
                    .contextMenu {
                        Button {
                            Task { await tuner.runSilentTune(force: true) }
                        } label: {
                            Label("بهینه‌سازی بی‌صدا برای اینترنت فعلی", systemImage: "waveform.path.ecg")
                        }
                        if !tuner.bestWarpEndpoint.isEmpty {
                            Button {
                                onCopy(tuner.bestWarpEndpoint)
                            } label: {
                                Label("کپی \(tuner.bestWarpEndpoint)", systemImage: "doc.on.doc")
                            }
                        }
                        Button {
                            onExpand()
                        } label: {
                            Label("نمایش همهٔ ابزارهای پوشه", systemImage: "square.grid.2x2")
                        }
                    }
                }

                Button(action: onExpand) {
                    ZStack {
                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                            .fill(accent.opacity(0.18))
                            .frame(height: 40)
                        Text(extra > 0 ? "+\(extra)" : "همه")
                            .font(.system(size: 12, weight: .heavy))
                            .foregroundStyle(accent)
                    }
                }
            }

            Button(action: onExpand) {
                Text(title)
                    .font(.system(size: 11.5, weight: .heavy))
                    .foregroundStyle(.white)
                    .lineLimit(1)
            }
        }
        .padding(10)
        .frame(maxWidth: .infinity)
        .background(
            RoundedRectangle(cornerRadius: 24, style: .continuous)
                .fill(Color(red: 0.11, green: 0.17, blue: 0.28).opacity(0.76))
        )
        .overlay(
            RoundedRectangle(cornerRadius: 24, style: .continuous)
                .strokeBorder(accent.opacity(0.38), lineWidth: 0.9)
        )
    }
}

private struct HarmonyFolderSheet<Dest: View>: View {
    let title: String
    let engines: [EngineKind]
    @ObservedObject var tuner: AdaptiveIspTuner
    let onCopy: (String) -> Void
    @ViewBuilder let destination: (EngineKind) -> Dest
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ZStack {
                SovereignTheme.velvetGradient.ignoresSafeArea()
                ScrollView {
                    LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 12), count: 3), spacing: 14) {
                        ForEach(engines) { engine in
                            NavigationLink(destination: destination(engine)) {
                                VStack(spacing: 6) {
                                    ZStack {
                                        RoundedRectangle(cornerRadius: 18, style: .continuous)
                                            .fill(SovereignTheme.glassCard)
                                            .frame(width: 58, height: 58)
                                        Image(systemName: engine.symbolName)
                                            .font(.system(size: 22, weight: .semibold))
                                            .foregroundStyle(SovereignTheme.roseGold)
                                    }
                                    Text(engine.titleFa)
                                        .font(.caption2.bold())
                                        .foregroundStyle(.white)
                                        .lineLimit(1)
                                }
                            }
                            .contextMenu {
                                Button {
                                    Task { await tuner.runSilentTune(force: true) }
                                } label: {
                                    Label("بهینه‌سازی بی‌صدا برای ISP", systemImage: "waveform.path.ecg")
                                }
                                if !tuner.bestWarpEndpoint.isEmpty {
                                    Button { onCopy(tuner.bestWarpEndpoint) } label: {
                                        Label("کپی \(tuner.bestWarpEndpoint)", systemImage: "doc.on.doc")
                                    }
                                }
                            }
                        }
                    }
                    .padding()
                }
            }
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("بستن") { dismiss() }.foregroundStyle(SovereignTheme.roseGold)
                }
            }
        }
        .environment(\.layoutDirection, .rightToLeft)
        .preferredColorScheme(.dark)
    }
}

private struct HarmonyControlCenterSheet: View {
    @ObservedObject var coordinator: SovereignCoordinator
    @ObservedObject var tuner: AdaptiveIspTuner
    let onCopy: (String) -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ZStack {
                SovereignTheme.velvetGradient.ignoresSafeArea()
                ScrollView {
                    VStack(spacing: 14) {
                        VelvetGlassCard {
                            VStack(alignment: .leading, spacing: 10) {
                                Text("حالت عبور ترافیک")
                                    .font(.subheadline.bold())
                                    .foregroundStyle(.white)
                                Picker("حالت", selection: $coordinator.runMode) {
                                    ForEach(TunnelRunMode.allCases) { mode in
                                        Text(mode.titleFa).tag(mode)
                                    }
                                }
                                .pickerStyle(.segmented)
                                .onChange(of: coordinator.runMode) { _ in coordinator.persistAll() }
                            }
                        }

                        VelvetGlassCard(active: tuner.isStrictIsp) {
                            VStack(alignment: .leading, spacing: 10) {
                                HStack {
                                    VStack(alignment: .leading) {
                                        Text("بهینه‌ساز بی‌صدای اپراتور")
                                            .font(.subheadline.bold())
                                            .foregroundStyle(.white)
                                        Text(tuner.ispNameFa)
                                            .font(.caption)
                                            .foregroundStyle(SovereignTheme.amberGlow)
                                    }
                                    Spacer()
                                    Button {
                                        Task { await tuner.runSilentTune(force: true) }
                                    } label: {
                                        Text(tuner.running ? "در حال اسکن..." : "اسکن مجدد")
                                            .font(.caption.bold())
                                            .foregroundStyle(.black)
                                            .padding(.horizontal, 12)
                                            .padding(.vertical, 6)
                                            .background(SovereignTheme.roseGold, in: Capsule())
                                    }
                                }
                                Text(tuner.recommendedTipFa)
                                    .font(.caption)
                                    .foregroundStyle(Color.white.opacity(0.76))

                                ForEach(tuner.workingEndpoints.prefix(5)) { hit in
                                    Button {
                                        onCopy("\(hit.ip):\(hit.port)")
                                    } label: {
                                        HStack {
                                            Text(hit.kind)
                                                .font(.caption2.bold())
                                                .foregroundStyle(SovereignTheme.amberGlow)
                                            Text("\(hit.ip):\(hit.port)")
                                                .font(.system(size: 12, design: .monospaced))
                                                .foregroundStyle(.white)
                                            Spacer()
                                            Text("\(hit.latencyMs) ms")
                                                .font(.caption2.bold())
                                                .foregroundStyle(SovereignTheme.emeraldConnected)
                                            Image(systemName: "doc.on.doc")
                                                .font(.caption2)
                                                .foregroundStyle(.white.opacity(0.6))
                                        }
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 8)
                                        .background(Color.white.opacity(0.06), in: RoundedRectangle(cornerRadius: 12))
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        }
                    }
                    .padding()
                }
            }
            .navigationTitle("کنترل‌سنتر پرسه OS")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("بستن") { dismiss() }.foregroundStyle(SovereignTheme.roseGold)
                }
            }
        }
        .environment(\.layoutDirection, .rightToLeft)
        .preferredColorScheme(.dark)
    }
}
