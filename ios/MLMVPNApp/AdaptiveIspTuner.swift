import Foundation
import Network

/// Silent Adaptive ISP & WARP/Cloudflare Endpoint Tuner for Parseh iOS (v4.1).
/// Quietly profiles active ISP (including strict fixed-line ISPs like TCI / Mokhaberat AS58224)
/// and probes reachable Cloudflare Anycast / stealth WARP endpoints without blocking the UI.
@MainActor
public final class AdaptiveIspTuner: ObservableObject {
    public static let shared = AdaptiveIspTuner()

    public struct EndpointHit: Identifiable, Codable {
        public var id: String { "\(ip):\(port)" }
        public let ip: String
        public let port: Int
        public let latencyMs: Int
        public let kind: String
    }

    @Published public private(set) var running = false
    @Published public private(set) var ispNameFa = "در حال شناسایی بی‌صدا..."
    @Published public private(set) var isStrictIsp = false
    @Published public private(set) var bestWarpEndpoint = ""
    @Published public private(set) var bestWarpMs: Int = -1
    @Published public private(set) var bestCfIp = ""
    @Published public private(set) var recommendedTipFa = "برای یافتن بهترین آی‌پی متناسب با اینترنت فعلی لمس کنید."
    @Published public private(set) var workingEndpoints: [EndpointHit] = []

    private let warpIps = [
        "188.114.96.1", "188.114.96.3", "188.114.97.1", "188.114.97.3",
        "188.114.98.1", "162.159.192.1", "162.159.192.5", "162.159.193.1"
    ]
    private let cfIps = [
        "104.16.132.229", "104.17.147.22", "104.18.2.161", "172.64.155.1", "188.114.96.3"
    ]

    private init() {
        loadSaved()
        Task { await runSilentTune(force: false) }
    }

    private func loadSaved() {
        let d = UserDefaults.standard
        if let name = d.string(forKey: "parseh_isp_name") { ispNameFa = name }
        isStrictIsp = d.bool(forKey: "parseh_isp_strict")
        bestWarpEndpoint = d.string(forKey: "parseh_best_warp") ?? ""
        bestWarpMs = d.integer(forKey: "parseh_best_warp_ms")
        bestCfIp = d.string(forKey: "parseh_best_cf") ?? ""
        if let tip = d.string(forKey: "parseh_isp_tip") { recommendedTipFa = tip }
    }

    public func runSilentTune(force: Bool = true) async {
        if running { return }
        let lastAt = UserDefaults.standard.double(forKey: "parseh_isp_at")
        if !force && lastAt > 0 && Date().timeIntervalSince1970 - lastAt < 1200 { return }
        running = true
        defer { running = false }

        // 1. Detect ISP silently
        if let url = URL(string: "https://ipwho.is/") {
            var req = URLRequest(url: url)
            req.timeoutInterval = 4.5
            if let (data, _) = try? await URLSession.shared.data(for: req),
               let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
               let conn = obj["connection"] as? [String: Any] {
                let raw = ((conn["isp"] as? String) ?? (conn["org"] as? String) ?? "").lowercased()
                let asn = conn["asn"] as? Int ?? 0
                if asn == 58224 || raw.contains("tci") || raw.contains("mokhaberat") {
                    ispNameFa = "مخابرات ایران (TCI)"; isStrictIsp = true
                } else if asn == 197207 || raw.contains("mci") {
                    ispNameFa = "همراه اول (MCI)"; isStrictIsp = false
                } else if asn == 44244 || raw.contains("irancell") {
                    ispNameFa = "ایرانسل (Irancell)"; isStrictIsp = false
                } else if asn == 31549 || raw.contains("shatel") {
                    ispNameFa = "شاتل (Shatel)"; isStrictIsp = true
                } else if asn == 43754 || raw.contains("asiatech") {
                    ispNameFa = "آسیاتک (Asiatech)"; isStrictIsp = true
                } else {
                    ispNameFa = ((conn["isp"] as? String) ?? "اینترنت فعال").prefix(26).description
                    isStrictIsp = false
                }
            }
        }

        // 2. Probe clean Cloudflare & WARP candidate IPs via NWConnection TCP:443
        var hits: [EndpointHit] = []
        let stealthPorts = isStrictIsp ? [500, 4500, 1701, 890] : [2408, 500, 4500, 890]
        for (i, ip) in warpIps.prefix(5).enumerated() {
            let ms = await tcpProbe(host: ip, port: 443)
            if ms > 0 {
                hits.append(EndpointHit(ip: ip, port: stealthPorts[i % stealthPorts.count], latencyMs: ms, kind: "WARP"))
            }
        }
        var bestCf = ""
        var bestCfLatency = Int.max
        for ip in cfIps.prefix(4) {
            let ms = await tcpProbe(host: ip, port: 443)
            if ms > 0 && ms < bestCfLatency {
                bestCfLatency = ms
                bestCf = ip
            }
        }
        hits.sort { $0.latencyMs < $1.latencyMs }
        workingEndpoints = hits
        if let top = hits.first {
            bestWarpEndpoint = "\(top.ip):\(top.port)"
            bestWarpMs = top.latencyMs
        }
        if !bestCf.isEmpty { bestCfIp = bestCf }
        recommendedTipFa = isStrictIsp
            ? "روی \(ispNameFa) پورت ۲۴۰۸ محدود است؛ \(bestWarpEndpoint.isEmpty ? "VLESS-Reality" : bestWarpEndpoint) پیشنهاد می‌شود."
            : "بهترین مسیر برای \(ispNameFa): \(bestWarpEndpoint.isEmpty ? bestCfIp : bestWarpEndpoint)"

        let d = UserDefaults.standard
        d.set(ispNameFa, forKey: "parseh_isp_name")
        d.set(isStrictIsp, forKey: "parseh_isp_strict")
        d.set(bestWarpEndpoint, forKey: "parseh_best_warp")
        d.set(bestWarpMs, forKey: "parseh_best_warp_ms")
        d.set(bestCfIp, forKey: "parseh_best_cf")
        d.set(recommendedTipFa, forKey: "parseh_isp_tip")
        d.set(Date().timeIntervalSince1970, forKey: "parseh_isp_at")
    }

    nonisolated private func tcpProbe(host: String, port: UInt16) async -> Int {
        guard let nwPort = NWEndpoint.Port(rawValue: port) else { return -1 }
        let start = Date()
        return await withCheckedContinuation { cont in
            let conn = NWConnection(host: NWEndpoint.Host(host), port: nwPort, using: .tcp)
            let gate = ResumeGate()
            conn.stateUpdateHandler = { state in
                switch state {
                case .ready:
                    let ms = max(1, Int(Date().timeIntervalSince(start) * 1000))
                    conn.cancel()
                    gate.finish(ms, cont)
                case .failed, .cancelled:
                    conn.cancel()
                    gate.finish(-1, cont)
                default:
                    break
                }
            }
            conn.start(queue: .global(qos: .utility))
            DispatchQueue.global().asyncAfter(deadline: .now() + 1.2) {
                conn.cancel()
                gate.finish(-1, cont)
            }
        }
    }

    private final class ResumeGate: @unchecked Sendable {
        private let lock = NSLock()
        private var done = false
        func finish(_ value: Int, _ cont: CheckedContinuation<Int, Never>) {
            lock.lock()
            let should = !done
            done = true
            lock.unlock()
            if should { cont.resume(returning: value) }
        }
    }
}
