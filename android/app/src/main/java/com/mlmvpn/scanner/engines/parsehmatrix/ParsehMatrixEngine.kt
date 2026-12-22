package com.mlmvpn.scanner.engines.parsehmatrix

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.preference.PreferenceManager
import com.mlmvpn.scanner.engines.dns.SmartDnsManager
import com.mlmvpn.scanner.engines.sanction.DefaultSanctionShield
import com.mlmvpn.scanner.quick.MlmPoolClient
import com.mlmvpn.scanner.utils.VpnConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Parseh Censorship-Resistant Server Matrix & Discovery Engine (v4.0).
 *
 * Designed to work inside heavily filtered networks (Iran) EVEN WITH NO VPN ACTIVE:
 *  - Dual DNS resolution: system DNS -> anti-poison DoH (Cloudflare 1.1.1.1 / Google 8.8.8.8 / 403/Shecan fallback).
 *  - 8-tier anti-filter mirror chain per feed:
 *      direct -> jsDelivr -> Fastly jsDelivr -> GCore jsDelivr -> Statically -> ghfast -> AllOrigins -> CodeTabs -> CorsProxy.
 *  - Rejects poisoned HTML block pages (`10.10.34.35`, `<html`, `<!doctype`).
 *  - Persisted user-defined custom subscription sources (`addCustomSource` / `toggleCustomSource` / `removeCustomSource`).
 *  - Per-source health diagnostics (mirror used, node count, OK/FAIL).
 *  - Parallel TCP liveness probing that marks dead/obsolete servers (`latencyMs == -2`) so users connect only to live nodes.
 */
object ParsehMatrixEngine {

    private const val TAG = "ParsehMatrix"
    const val NODE_ID = "__parseh_matrix__"
    private const val PREF_CUSTOM_SOURCES = "parseh_matrix_custom_sources_v1"

    enum class ProtoFilter(val id: String, val labelFa: String) {
        ALL("all", "همه"),
        REALITY("reality", "Reality"),
        HYSTERIA2("hy2", "Hysteria 2"),
        XHTTP("xhttp", "XHTTP / CDN"),
        TROJAN("trojan", "Trojan"),
        SHADOWSOCKS("ss", "Shadowsocks"),
    }

    data class MatrixNode(
        val id: String,
        val title: String,
        val protocolBadge: String,
        val filterKind: ProtoFilter,
        val host: String,
        val port: Int,
        val rawUri: String,
        val sourceRepo: String,
        /** > 0 = reachable ms, -1 = untested, -2 = dead/timeout */
        val latencyMs: Int = -1,
    )

    data class FeedSpec(
        val id: String,
        val name: String,
        val primaryUrl: String,
        val enabled: Boolean = true,
        val isCustom: Boolean = false,
    )

    data class SourceHealth(
        val name: String,
        val ok: Boolean,
        val mirrorUsed: String,
        val nodeCount: Int,
        val isCustom: Boolean = false,
    )

    val BUILTIN_FEEDS: List<FeedSpec> = listOf(
        FeedSpec("radikal", "0xRadikal Verified", "https://raw.githubusercontent.com/0xRadikal/Free-v2ray-Configs/main/verified/configs.txt"),
        FeedSpec("matin", "MatinGhanbari", "https://raw.githubusercontent.com/MatinGhanbari/v2ray-configs/main/subscriptions/v2ray/super-sub.txt"),
        FeedSpec("barry", "Barry-Far Pool", "https://raw.githubusercontent.com/barry-far/V2ray-Configs/main/Sub1.txt"),
        FeedSpec("ebrasha", "Ebrasha Public", "https://raw.githubusercontent.com/ebrasha/free-v2ray-public-list/main/all_extracted_configs.txt"),
        FeedSpec("nirevil", "NiREvil VLESS", "https://raw.githubusercontent.com/NiREvil/vless/main/sub/SSTime"),
        FeedSpec("epodonios", "Epodonios Multi", "https://raw.githubusercontent.com/Epodonios/v2ray-configs/main/All_Configs_Sub.txt"),
        FeedSpec("surf_hy2", "TGParse Hysteria2", "https://raw.githubusercontent.com/Surfboardv2ray/TGParse/main/splitted/hysteria2"),
        FeedSpec("soroush_rel", "Soroush Reality", "https://raw.githubusercontent.com/soroushmirzaei/telegram-configs-collector/main/protocols/reality"),
        FeedSpec("soroush_trj", "Soroush Trojan", "https://raw.githubusercontent.com/soroushmirzaei/telegram-configs-collector/main/protocols/trojan"),
        FeedSpec("soroush_ss", "Soroush Shadowsocks", "https://raw.githubusercontent.com/soroushmirzaei/telegram-configs-collector/main/protocols/shadowsocks"),
        FeedSpec("mohamadfg", "MohamadFG Mixed", "https://raw.githubusercontent.com/mohamadfg-dev/telegram-v2ray-configs-collector/main/category/vless.txt"),
        FeedSpec("yebekhe", "Yebekhe Sub", "https://raw.githubusercontent.com/yebekhe/TVC/main/subscriptions/xray/normal/mix"),
    )

    data class UiState(
        val filter: ProtoFilter = ProtoFilter.ALL,
        val nodes: List<MatrixNode> = emptyList(),
        val customSources: List<FeedSpec> = emptyList(),
        val sourceHealth: List<SourceHealth> = emptyList(),
        val loading: Boolean = false,
        val racing: Boolean = false,
        val liveOnly: Boolean = false,
        val statusText: String = "آمادهٔ دریافت ضد‌فیلتر از ۱۲+ مخزن گیت‌هاب، CDN و منابع دلخواه شما",
        val connectedTitle: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    @Volatile
    private var initialized = false

    private val bootstrapDnsClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    private fun resolveViaDoh(hostname: String): List<InetAddress> {
        val dohEndpoints = listOf(
            "https://1.1.1.1/dns-query?name=$hostname&type=A",
            "https://dns.google/resolve?name=$hostname&type=A",
        )
        for (url in dohEndpoints) {
            val res = runCatching {
                val req = Request.Builder().url(url).header("Accept", "application/dns-json").get().build()
                bootstrapDnsClient.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) return@use emptyList<InetAddress>()
                    val json = JSONObject(r.body?.string().orEmpty())
                    val ans = json.optJSONArray("Answer") ?: return@use emptyList<InetAddress>()
                    buildList {
                        for (i in 0 until ans.length()) {
                            val obj = ans.optJSONObject(i) ?: continue
                            if (obj.optInt("type") == 1) {
                                val ip = obj.optString("data").trim()
                                if (ip.isNotEmpty() && !ip.startsWith("10.10.34.")) {
                                    add(InetAddress.getByName(ip))
                                }
                            }
                        }
                    }
                }
            }.getOrDefault(emptyList())
            if (res.isNotEmpty()) return res
        }
        return emptyList()
    }

    private val smartDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val sys = runCatching { Dns.SYSTEM.lookup(hostname) }.getOrDefault(emptyList())
            val clean = sys.filterNot { it.hostAddress?.startsWith("10.10.34.") == true }
            if (clean.isNotEmpty()) return clean
            val doh = resolveViaDoh(hostname)
            if (doh.isNotEmpty()) return doh
            return Dns.SYSTEM.lookup(hostname)
        }
    }

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(smartDns)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(9, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val list = loadCustomSources(context)
        _state.update { it.copy(customSources = list) }
    }

    private fun loadCustomSources(context: Context): List<FeedSpec> {
        val raw = PreferenceManager.getDefaultSharedPreferences(context)
            .getString(PREF_CUSTOM_SOURCES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("url").trim()
                    if (url.isBlank()) continue
                    add(
                        FeedSpec(
                            id = o.optString("id", "c_${i}_${url.hashCode()}"),
                            name = o.optString("name", "منبع دلخواه").ifBlank { "منبع دلخواه" },
                            primaryUrl = url,
                            enabled = o.optBoolean("enabled", true),
                            isCustom = true,
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveCustomSources(context: Context, list: List<FeedSpec>) {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("name", s.name)
                put("url", s.primaryUrl)
                put("enabled", s.enabled)
            })
        }
        PreferenceManager.getDefaultSharedPreferences(context)
            .edit()
            .putString(PREF_CUSTOM_SOURCES, arr.toString())
            .apply()
    }

    fun addCustomSource(context: Context, name: String, url: String): Boolean {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("https://") && !cleanUrl.startsWith("http://")) return false
        init(context)
        val cleanName = name.trim().ifBlank {
            runCatching { Uri.parse(cleanUrl).host }.getOrNull().orEmpty().ifBlank { "منبع دلخواه" }
        }
        val item = FeedSpec(
            id = "custom_${System.currentTimeMillis()}",
            name = cleanName.take(36),
            primaryUrl = cleanUrl,
            enabled = true,
            isCustom = true,
        )
        val updated = _state.value.customSources + item
        saveCustomSources(context, updated)
        _state.update { it.copy(customSources = updated) }
        return true
    }

    fun removeCustomSource(context: Context, id: String) {
        init(context)
        val updated = _state.value.customSources.filterNot { it.id == id }
        saveCustomSources(context, updated)
        _state.update { it.copy(customSources = updated) }
    }

    fun toggleCustomSource(context: Context, id: String) {
        init(context)
        val updated = _state.value.customSources.map {
            if (it.id == id) it.copy(enabled = !it.enabled) else it
        }
        saveCustomSources(context, updated)
        _state.update { it.copy(customSources = updated) }
    }

    fun setFilter(f: ProtoFilter) {
        _state.update { it.copy(filter = f) }
    }

    fun setLiveOnly(only: Boolean) {
        _state.update { it.copy(liveOnly = only) }
    }

    /**
     * Generates an ordered anti-filter mirror chain for any GitHub or arbitrary subscription URL.
     * Each entry is Pair(mirrorLabel, url).
     */
    private fun buildMirrorChain(rawUrl: String): List<Pair<String, String>> {
        val u = rawUrl.trim()
        val enc = runCatching { URLEncoder.encode(u, "UTF-8") }.getOrDefault(u)
        val out = ArrayList<Pair<String, String>>(9)

        val ghRegex = Regex("^https?://raw\\.githubusercontent\\.com/([^/]+)/([^/]+)/(?:refs/heads/)?([^/]+)/(.+)$")
        val m = ghRegex.matchEntire(u)
        if (m != null) {
            val (owner, repo, branch, path) = m.destructured
            // CDNs first: far more resilient inside Iran without VPN than raw.githubusercontent.com
            out.add("jsDelivr" to "https://cdn.jsdelivr.net/gh/$owner/$repo@$branch/$path")
            out.add("Fastly-CDN" to "https://fastly.jsdelivr.net/gh/$owner/$repo@$branch/$path")
            out.add("GCore-CDN" to "https://gcore.jsdelivr.net/gh/$owner/$repo@$branch/$path")
            out.add("Statically" to "https://cdn.statically.io/gh/$owner/$repo/$branch/$path")
            out.add("Direct" to u)
            out.add("GHFast" to "https://ghfast.top/$u")
        } else {
            out.add("Direct" to u)
        }
        out.add("AllOrigins" to "https://api.allorigins.win/raw?url=$enc")
        out.add("CodeTabs" to "https://api.codetabs.com/v1/proxy?quest=$enc")
        out.add("CorsProxy" to "https://corsproxy.io/?$enc")
        return out
    }

    private fun decodeMaybeBase64(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.contains("://")) return trimmed
        return runCatching {
            String(Base64.decode(trimmed, Base64.DEFAULT), Charsets.UTF_8)
        }.getOrDefault(trimmed)
    }

    private fun looksPoisoned(body: String): Boolean {
        val sample = body.take(260).lowercase()
        return sample.contains("<!doctype html") || sample.contains("<html") || sample.contains("10.10.34.35")
    }

    private fun parseSingleUri(line: String, source: String): MatrixNode? {
        val u = line.trim()
        if (u.length < 14 || u.length > 2200) return null
        val lower = u.lowercase()

        if (lower.startsWith("hysteria2://") || lower.startsWith("hy2://")) {
            return runCatching {
                val norm = if (lower.startsWith("hy2://")) "hysteria2://" + u.substring(6) else u
                val parsed = Uri.parse(norm)
                val host = parsed.host?.trim().orEmpty()
                val port = if (parsed.port > 0) parsed.port else 443
                if (host.isEmpty()) return null
                val remark = parsed.fragment?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
                    ?.takeIf { it.isNotBlank() } ?: "$host:$port"
                MatrixNode(
                    id = Integer.toHexString(u.hashCode()),
                    title = remark.take(44),
                    protocolBadge = "HYSTERIA 2",
                    filterKind = ProtoFilter.HYSTERIA2,
                    host = host,
                    port = port,
                    rawUri = norm,
                    sourceRepo = source,
                )
            }.getOrNull()
        }

        if (!lower.startsWith("vless://") && !lower.startsWith("vmess://") &&
            !lower.startsWith("trojan://") && !lower.startsWith("ss://")
        ) return null

        val cfg = runCatching { VpnConfig.parseUri(u) }.getOrNull() ?: return null
        if (cfg.address.isBlank() || cfg.port <= 0) return null

        val (badge, kind) = when {
            lower.contains("security=reality") -> "REALITY" to ProtoFilter.REALITY
            lower.contains("type=xhttp") || lower.contains("type=ws") -> "XHTTP / CDN" to ProtoFilter.XHTTP
            cfg.protocol == "trojan" -> "TROJAN TLS" to ProtoFilter.TROJAN
            cfg.protocol == "ss" -> "SHADOWSOCKS" to ProtoFilter.SHADOWSOCKS
            else -> cfg.protocol.uppercase() to ProtoFilter.XHTTP
        }

        return MatrixNode(
            id = Integer.toHexString(u.hashCode()),
            title = cfg.name.ifBlank { "${cfg.address}:${cfg.port}" }.replace(Regex("(?i)(mlmvpn|mlm[_ -]?vpn|@mlmvpn)"), "Parseh").take(44),
            protocolBadge = badge,
            filterKind = kind,
            host = cfg.address,
            port = cfg.port,
            rawUri = u,
            sourceRepo = source,
        )
    }

    /**
     * Converts a `hysteria2://` link into a full native Xray-v26 JSON configuration with
     * Default Anti-Sanction and Smart DNS Manager integrated.
     */
    fun buildNodePayloadForVpnService(context: Context, node: MatrixNode, localPort: Int): String {
        if (node.filterKind != ProtoFilter.HYSTERIA2) {
            return node.rawUri
        }
        val parsed = Uri.parse(node.rawUri)
        val auth = parsed.userInfo?.trim().orEmpty()
        val sni = parsed.getQueryParameter("sni")?.takeIf { it.isNotBlank() } ?: node.host
        val insecure = parsed.getQueryParameter("insecure") == "1" || parsed.getQueryParameter("insecure") == "true"
        val obfs = parsed.getQueryParameter("obfs")?.trim().orEmpty()
        val obfsPass = parsed.getQueryParameter("obfs-password")?.trim().orEmpty()
        val mport = parsed.getQueryParameter("mport")?.trim().orEmpty()

        val json = JSONObject()
        json.put("log", JSONObject().put("loglevel", "warning"))
        json.put("inbounds", JSONArray()
            .put(JSONObject().apply {
                put("port", localPort)
                put("listen", "127.0.0.1")
                put("protocol", "mixed")
                put("tag", "socks")
                put("settings", JSONObject().apply { put("auth", "noauth"); put("udp", true) })
                put("sniffing", JSONObject().apply {
                    put("enabled", true)
                    put("destOverride", JSONArray().put("http").put("tls").put("fakedns"))
                })
            })
            .put(JSONObject().apply {
                put("port", localPort + 10000)
                put("listen", "127.0.0.1")
                put("protocol", "http")
                put("tag", "http")
            })
        )

        val stream = JSONObject().apply {
            put("network", "hysteria")
            put("security", "tls")
            put("hysteriaSettings", JSONObject().apply {
                put("version", 2)
                put("auth", auth)
            })
            put("tlsSettings", JSONObject().apply {
                put("serverName", sni)
                put("alpn", JSONArray().put("h3"))
                if (insecure) put("allowInsecure", true)
            })
            if (obfs == "salamander" && obfsPass.isNotEmpty()) {
                put("finalmask", JSONObject().apply {
                    put("udp", JSONArray().put(JSONObject().apply {
                        put("type", "salamander")
                        put("settings", JSONObject().put("password", obfsPass))
                    }))
                })
            } else if (mport.contains('-')) {
                put("finalmask", JSONObject().apply {
                    put("quicParams", JSONObject().put("udpHop", JSONObject().apply {
                        put("ports", mport)
                        put("interval", 30)
                    }))
                })
            }
        }

        json.put("outbounds", JSONArray()
            .put(JSONObject().apply {
                put("tag", "proxy")
                put("protocol", "hysteria")
                put("settings", JSONObject().apply {
                    put("version", 2)
                    put("address", node.host)
                    put("port", node.port)
                })
                put("streamSettings", stream)
            })
            .put(JSONObject().apply { put("tag", "direct"); put("protocol", "freedom") })
            .put(JSONObject().apply { put("tag", "blocked"); put("protocol", "blackhole") })
            .put(JSONObject().apply { put("tag", "dns-out"); put("protocol", "dns") })
        )

        val dnsServers = JSONArray()
        val smartDoh = SmartDnsManager.activeDohOrIp(context)
        if (!smartDoh.isNullOrBlank()) {
            dnsServers.put(smartDoh)
        }
        if (DefaultSanctionShield.enabled) {
            dnsServers.put(JSONObject().apply {
                put("address", "https://1.1.1.1/dns-query")
                put("domains", DefaultSanctionShield.xrayDomainMatchersJson())
                put("tag", "sanction-tunnel-dns")
            })
        }
        dnsServers.put("https://1.1.1.1/dns-query")
        dnsServers.put("fakedns")
        json.put("dns", JSONObject().put("servers", dnsServers))
        json.put("fakedns", JSONArray().put(JSONObject().apply {
            put("ipPool", "198.18.0.0/15"); put("poolSize", 65535)
        }))

        val rules = JSONArray()
        rules.put(JSONObject().apply { put("type", "field"); put("port", 53); put("outboundTag", "dns-out") })
        rules.put(JSONObject().apply {
            put("type", "field")
            put("domain", JSONArray().put("geosite:category-ir").put("regexp:.*\\.ir$"))
            put("outboundTag", "direct")
        })
        rules.put(JSONObject().apply { put("type", "field"); put("port", "0-65535"); put("outboundTag", "proxy") })
        json.put("routing", JSONObject().apply { put("domainStrategy", "AsIs"); put("rules", rules) })
        return json.toString()
    }

    suspend fun refreshFeeds(context: Context) = withContext(Dispatchers.IO) {
        init(context)
        if (_state.value.loading) return@withContext
        _state.update {
            it.copy(
                loading = true,
                statusText = "در حال دریافت ضد‌فیلتر از CDN‌ها، گیت‌هاب و منابع دلخواه (بدون نیاز به VPN)...",
            )
        }

        val collected = LinkedHashMap<String, MatrixNode>(1800)
        val health = ArrayList<SourceHealth>()

        // 1. Seed from Parseh FastPool verified shards
        val poolNodes = runCatching {
            val out = ArrayList<MatrixNode>()
            for (qn in MlmPoolClient.fetch(context).take(220)) {
                parseSingleUri(qn.uri, "FastPool")?.let { out.add(it) }
            }
            out
        }.getOrDefault(emptyList())
        poolNodes.forEach { n -> collected.putIfAbsent("${n.host}:${n.port}:${n.protocolBadge}", n) }
        health.add(SourceHealth("FastPool", poolNodes.isNotEmpty(), "pool", poolNodes.size, false))

        // 2. Fetch built-in + enabled custom feeds through the 8-tier anti-filter mirror chain
        val allSpecs = BUILTIN_FEEDS + _state.value.customSources.filter { it.enabled }
        val results = coroutineScope {
            allSpecs.map { spec ->
                async {
                    for ((mirrorLabel, url) in buildMirrorChain(spec.primaryUrl)) {
                        try {
                            val req = Request.Builder()
                                .url(url)
                                .header("User-Agent", "Parseh/4.0")
                                .get()
                                .build()
                            val body = http.newCall(req).execute().use { r ->
                                if (!r.isSuccessful) null else r.body?.string()
                            }
                            if (!body.isNullOrBlank() && !looksPoisoned(body)) {
                                val decoded = decodeMaybeBase64(body)
                                val parsed = ArrayList<MatrixNode>()
                                val maxLines = if (spec.isCustom) 600 else 220
                                val maxKeep = if (spec.isCustom) 200 else 90
                                for (line in decoded.lineSequence().take(maxLines)) {
                                    parseSingleUri(line, spec.name)?.let { parsed.add(it) }
                                    if (parsed.size >= maxKeep) break
                                }
                                if (parsed.isNotEmpty()) {
                                    return@async SourceHealth(spec.name, true, mirrorLabel, parsed.size, spec.isCustom) to parsed
                                }
                            }
                        } catch (e: Exception) {
                            Log.d(TAG, "feed ${spec.name} [$mirrorLabel] miss: ${e.javaClass.simpleName}")
                        }
                    }
                    SourceHealth(spec.name, false, "offline", 0, spec.isCustom) to emptyList<MatrixNode>()
                }
            }.awaitAll()
        }

        for ((h, list) in results) {
            health.add(h)
            for (n in list) {
                collected.putIfAbsent("${n.host}:${n.port}:${n.protocolBadge}", n)
            }
        }

        val okCount = health.count { it.ok }
        val allNodes = collected.values.toList()
        _state.update {
            it.copy(
                loading = false,
                nodes = allNodes,
                sourceHealth = health,
                statusText = "${allNodes.size} سرور از $okCount/${health.size} منبع سالم دریافت شد • دکمهٔ «تست زنده» را بزنید",
            )
        }
    }

    /**
     * Tests real TCP reachability across up to 48 servers matching the active filter.
     * Reachable servers get positive `latencyMs`; dead/unreachable servers get `-2` so stale
     * links are clearly flagged and can be hidden with `liveOnly`.
     */
    suspend fun raceAndPickBest(context: Context): MatrixNode? = withContext(Dispatchers.IO) {
        init(context)
        if (_state.value.nodes.isEmpty()) refreshFeeds(context)
        val curFilter = _state.value.filter
        val pool = _state.value.nodes.filter { curFilter == ProtoFilter.ALL || it.filterKind == curFilter }
            .ifEmpty { _state.value.nodes }
        if (pool.isEmpty()) return@withContext null

        val targetSlice = pool.take(48)
        _state.update { it.copy(racing = true, statusText = "در حال تست واقعی اتصال روی ${targetSlice.size} سرور...") }
        val measured = HashMap<String, Int>()

        for (chunk in targetSlice.chunked(16)) {
            val res = coroutineScope {
                chunk.map { n ->
                    async {
                        val t0 = System.currentTimeMillis()
                        try {
                            Socket().use { s -> s.connect(InetSocketAddress(n.host, n.port), 1500) }
                            n.id to (System.currentTimeMillis() - t0).toInt().coerceAtLeast(1)
                        } catch (_: Exception) {
                            n.id to -2
                        }
                    }
                }.awaitAll()
            }
            res.forEach { (id, ms) -> measured[id] = ms }
        }

        val updated = _state.value.nodes.map { n ->
            val ms = measured[n.id]
            if (ms != null) n.copy(latencyMs = ms) else n
        }.sortedWith(
            compareBy<MatrixNode> {
                when {
                    it.latencyMs > 0 -> 0
                    it.latencyMs == -1 -> 1
                    else -> 2
                }
            }.thenBy { if (it.latencyMs > 0) it.latencyMs else Int.MAX_VALUE }
        )

        val liveCount = updated.count { it.latencyMs > 0 && (curFilter == ProtoFilter.ALL || it.filterKind == curFilter) }
        val best = updated.firstOrNull { it.latencyMs > 0 && (curFilter == ProtoFilter.ALL || it.filterKind == curFilter) }
            ?: updated.firstOrNull { it.latencyMs > 0 }

        _state.update {
            it.copy(
                racing = false,
                nodes = updated,
                liveOnly = if (liveCount > 0) true else it.liveOnly,
                connectedTitle = best?.title,
                statusText = if (best != null)
                    "$liveCount سرور زنده پیدا شد • سریع‌ترین: ${best.protocolBadge} (${best.latencyMs} ms)"
                else
                    "هیچ سروری در این فیلتر پاسخ نداد؛ روی پروتکل دیگر یا منبع جدید تست کنید",
            )
        }
        best
    }
}
