package com.mlmvpn.scanner.engines.multihop

import android.content.Context
import androidx.preference.PreferenceManager
import com.mlmvpn.scanner.engines.dns.SmartDnsManager
import com.mlmvpn.scanner.engines.sanction.DefaultSanctionShield
import com.mlmvpn.scanner.quick.MlmPoolClient
import com.mlmvpn.scanner.utils.VpnConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * True Double-Hop & Triple-Hop VPN Chaining Engine («اتصال زنجیره‌ای ۲پل و ۳پل») — Parseh v4.0.
 *
 * Chains 2 or 3 hops sequentially using Xray-core's native `streamSettings.sockopt.dialerProxy`:
 *   Device TUN -> Hop 1 (Entry) -> Hop 2 (Middle) -> [Hop 3 (Exit)] -> Internet
 *
 * Also supports chaining onto local SOCKS5 listeners of running engines (Direct DPI :20860,
 * ByeDPI :20862, WARP/Aether :20810, Psiphon :20830, Tor :20820, Geph :9909, Lantern :20840),
 * or live pool nodes (VLESS / Reality / Trojan / VMess / Shadowsocks) & custom URIs!
 */
object MultiHopManager {

    const val NODE_ID = "__parseh_multihop__"

    private const val PREF_HOP1 = "parseh_mh_hop1_v1"
    private const val PREF_HOP2 = "parseh_mh_hop2_v1"
    private const val PREF_HOP3 = "parseh_mh_hop3_v1"
    private const val PREF_CUSTOM1 = "parseh_mh_c1_v1"
    private const val PREF_CUSTOM2 = "parseh_mh_c2_v1"
    private const val PREF_CUSTOM3 = "parseh_mh_c3_v1"

    data class HopOption(
        val id: String,
        val labelFa: String,
        val kind: Kind,
        val localPort: Int = 0,
        val badge: String,
    )

    enum class Kind { NONE, LOCAL_SOCKS, FAST_POOL_REALITY, FAST_POOL_WS, FAST_POOL_TROJAN, FAST_POOL_ANY, CUSTOM_URI }

    val HOP_OPTIONS: List<HopOption> = listOf(
        HopOption("none", "غیرفعال (بدون این پل)", Kind.NONE, badge = "OFF"),
        HopOption("pool_reality", "استخر پرسرعت (VLESS-Reality)", Kind.FAST_POOL_REALITY, badge = "REALITY"),
        HopOption("pool_ws", "استخر پرسرعت (CDN / WS / XHTTP)", Kind.FAST_POOL_WS, badge = "CDN"),
        HopOption("pool_trojan", "استخر پرسرعت (Trojan TLS)", Kind.FAST_POOL_TROJAN, badge = "TROJAN"),
        HopOption("pool_any", "سریع‌ترین نود تصادفی استخر", Kind.FAST_POOL_ANY, badge = "AUTO"),
        HopOption("local_direct", "اتصال مستقیم DPI (پورت محلی 20860)", Kind.LOCAL_SOCKS, localPort = 20860, badge = "DIRECT"),
        HopOption("local_byedpi", "ByeDPI آزاد (پورت محلی 20862)", Kind.LOCAL_SOCKS, localPort = 20862, badge = "BYEDPI"),
        HopOption("local_aether", "وارپ / ایتر (پورت محلی 20810)", Kind.LOCAL_SOCKS, localPort = 20810, badge = "WARP"),
        HopOption("local_psiphon", "سایفون (پورت محلی 20830)", Kind.LOCAL_SOCKS, localPort = 20830, badge = "PSIPHON"),
        HopOption("local_tor", "تور (پورت محلی 20820)", Kind.LOCAL_SOCKS, localPort = 20820, badge = "TOR"),
        HopOption("local_geph", "گف ۵ (پورت محلی 9909)", Kind.LOCAL_SOCKS, localPort = 9909, badge = "GEPH"),
        HopOption("local_lantern", "لنترن (پورت محلی 20840)", Kind.LOCAL_SOCKS, localPort = 20840, badge = "LANTERN"),
        HopOption("custom", "لینک کانفیگ دلخواه (vless/vmess/trojan/ss)", Kind.CUSTOM_URI, badge = "CUSTOM"),
    )

    data class UiState(
        val hop1: String = "pool_ws",
        val hop2: String = "pool_reality",
        val hop3: String = "none",
        val custom1: String = "",
        val custom2: String = "",
        val custom3: String = "",
        val busy: Boolean = false,
        val statusText: String = "آماده ساخت تونل زنجیره‌ای ۲پل یا ۳پل",
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    fun init(context: Context) {
        val p = PreferenceManager.getDefaultSharedPreferences(context)
        _state.update {
            it.copy(
                hop1 = p.getString(PREF_HOP1, "pool_ws") ?: "pool_ws",
                hop2 = p.getString(PREF_HOP2, "pool_reality") ?: "pool_reality",
                hop3 = p.getString(PREF_HOP3, "none") ?: "none",
                custom1 = p.getString(PREF_CUSTOM1, "") ?: "",
                custom2 = p.getString(PREF_CUSTOM2, "") ?: "",
                custom3 = p.getString(PREF_CUSTOM3, "") ?: "",
            )
        }
    }

    fun setHop(context: Context, index: Int, id: String, customUri: String? = null) {
        val ed = PreferenceManager.getDefaultSharedPreferences(context).edit()
        when (index) {
            1 -> {
                ed.putString(PREF_HOP1, id)
                if (customUri != null) ed.putString(PREF_CUSTOM1, customUri.trim())
                _state.update { it.copy(hop1 = id, custom1 = customUri?.trim() ?: it.custom1) }
            }
            2 -> {
                ed.putString(PREF_HOP2, id)
                if (customUri != null) ed.putString(PREF_CUSTOM2, customUri.trim())
                _state.update { it.copy(hop2 = id, custom2 = customUri?.trim() ?: it.custom2) }
            }
            3 -> {
                ed.putString(PREF_HOP3, id)
                if (customUri != null) ed.putString(PREF_CUSTOM3, customUri.trim())
                _state.update { it.copy(hop3 = id, custom3 = customUri?.trim() ?: it.custom3) }
            }
        }
        ed.apply()
    }

    private fun outboundFromOption(
        opt: HopOption,
        tag: String,
        customUri: String,
        dialerProxyTag: String?,
        pool: List<com.mlmvpn.scanner.quick.QuickNode>,
        usedHosts: MutableSet<String>,
    ): Pair<JSONObject, String>? {
        val ob: JSONObject
        val desc: String

        when (opt.kind) {
            Kind.NONE -> return null
            Kind.LOCAL_SOCKS -> {
                ob = JSONObject().apply {
                    put("tag", tag)
                    put("protocol", "socks")
                    put("settings", JSONObject().put("servers", JSONArray().put(
                        JSONObject().put("address", "127.0.0.1").put("port", opt.localPort)
                    )))
                }
                desc = "${opt.badge}(:${opt.localPort})"
            }
            Kind.CUSTOM_URI -> {
                val cfg = runCatching { VpnConfig.parseUri(customUri) }.getOrNull() ?: return null
                ob = buildXrayOutbound(cfg, tag) ?: return null
                desc = "${cfg.protocol.uppercase()}(${cfg.address.take(18)})"
            }
            Kind.FAST_POOL_REALITY, Kind.FAST_POOL_WS, Kind.FAST_POOL_TROJAN, Kind.FAST_POOL_ANY -> {
                val match = pool.filter { it.host !in usedHosts }.let { rem ->
                    when (opt.kind) {
                        Kind.FAST_POOL_REALITY -> rem.filter { it.uri.contains("security=reality", true) }
                        Kind.FAST_POOL_WS -> rem.filter { it.uri.contains("type=ws", true) || it.uri.contains("type=xhttp", true) }
                        Kind.FAST_POOL_TROJAN -> rem.filter { it.protocol.equals("trojan", true) }
                        else -> rem
                    }.ifEmpty { rem }
                }.firstOrNull() ?: return null
                usedHosts.add(match.host)
                val cfg = runCatching { VpnConfig.parseUri(match.uri) }.getOrNull() ?: return null
                ob = buildXrayOutbound(cfg, tag) ?: return null
                desc = "${match.country?.takeIf { it.isNotBlank() } ?: "GL"}:${match.protocol.uppercase()}"
            }
        }

        if (dialerProxyTag != null) {
            val stream = ob.optJSONObject("streamSettings") ?: JSONObject().also { ob.put("streamSettings", it) }
            val sockopt = stream.optJSONObject("sockopt") ?: JSONObject().also { stream.put("sockopt", it) }
            sockopt.put("dialerProxy", dialerProxyTag)
        }
        return ob to desc
    }

    private fun buildXrayOutbound(cfg: VpnConfig, tag: String): JSONObject? {
        return when (cfg.protocol.lowercase()) {
            "vless" -> JSONObject().apply {
                put("tag", tag)
                put("protocol", "vless")
                put("settings", JSONObject().put("vnext", JSONArray().put(JSONObject().apply {
                    put("address", cfg.address)
                    put("port", cfg.port)
                    put("users", JSONArray().put(JSONObject().apply {
                        put("id", cfg.uuid)
                        put("encryption", "none")
                        if (cfg.flow.isNotBlank()) put("flow", cfg.flow)
                    }))
                })))
                put("streamSettings", buildStream(cfg))
            }
            "trojan" -> JSONObject().apply {
                put("tag", tag)
                put("protocol", "trojan")
                put("settings", JSONObject().put("servers", JSONArray().put(JSONObject().apply {
                    put("address", cfg.address)
                    put("port", cfg.port)
                    put("password", cfg.password.ifBlank { cfg.uuid })
                })))
                put("streamSettings", buildStream(cfg))
            }
            "vmess" -> JSONObject().apply {
                put("tag", tag)
                put("protocol", "vmess")
                put("settings", JSONObject().put("vnext", JSONArray().put(JSONObject().apply {
                    put("address", cfg.address)
                    put("port", cfg.port)
                    put("users", JSONArray().put(JSONObject().apply {
                        put("id", cfg.uuid)
                        put("alterId", cfg.alterId)
                        put("security", cfg.vmessSecurity.ifBlank { "auto" })
                    }))
                })))
                put("streamSettings", buildStream(cfg))
            }
            "ss", "shadowsocks" -> JSONObject().apply {
                put("tag", tag)
                put("protocol", "shadowsocks")
                put("settings", JSONObject().put("servers", JSONArray().put(JSONObject().apply {
                    put("address", cfg.address)
                    put("port", cfg.port)
                    put("method", cfg.method.ifBlank { "chacha20-ietf-poly1305" })
                    put("password", cfg.password)
                })))
                put("streamSettings", JSONObject().put("network", "tcp"))
            }
            else -> null
        }
    }

    private fun buildStream(cfg: VpnConfig): JSONObject = JSONObject().apply {
        val net = cfg.network.ifBlank { "tcp" }.lowercase()
        put("network", net)
        if (cfg.tls.equals("reality", true)) {
            put("security", "reality")
            put("realitySettings", JSONObject().apply {
                put("serverName", cfg.sni.ifBlank { cfg.address })
                put("fingerprint", cfg.fingerprint.ifBlank { "chrome" })
                put("publicKey", cfg.publicKey)
                put("shortId", cfg.shortId)
            })
        } else if (cfg.tls.equals("tls", true) || cfg.port == 443) {
            put("security", "tls")
            put("tlsSettings", JSONObject().apply {
                put("serverName", cfg.sni.ifBlank { cfg.wsHost.ifBlank { cfg.address } })
                put("fingerprint", cfg.fingerprint.ifBlank { "chrome" })
                put("allowInsecure", true)
            })
        }
        when (net) {
            "ws" -> put("wsSettings", JSONObject().apply {
                put("path", cfg.wsPath.ifBlank { "/" })
                if (cfg.wsHost.isNotBlank()) put("headers", JSONObject().put("Host", cfg.wsHost))
            })
            "grpc" -> put("grpcSettings", JSONObject().apply {
                put("serviceName", cfg.serviceName)
            })
            "xhttp", "splithttp" -> put("xhttpSettings", JSONObject().apply {
                put("path", cfg.xhttpPath.ifBlank { cfg.wsPath.ifBlank { "/" } })
                if (cfg.xhttpHost.isNotBlank()) put("host", cfg.xhttpHost)
                put("mode", cfg.xhttpMode.ifBlank { "auto" })
            })
        }
    }

    /**
     * Builds the full chained Xray JSON (`hop1 -> hop2 -> [hop3] -> Internet`) ready for `MyVpnService`.
     */
    suspend fun buildChainedConfigJson(context: Context, localPort: Int): String? = withContext(Dispatchers.IO) {
        init(context)
        val st = _state.value
        _state.update { it.copy(busy = true, statusText = "در حال دریافت نودها و ساخت زنجیره چندپل...") }

        try {
            val pool = runCatching { MlmPoolClient.fetch(context) }.getOrDefault(emptyList())
            val usedHosts = mutableSetOf<String>()

            val specs = listOf(
                Triple(HOP_OPTIONS.firstOrNull { it.id == st.hop1 } ?: HOP_OPTIONS[0], st.custom1, "hop-1"),
                Triple(HOP_OPTIONS.firstOrNull { it.id == st.hop2 } ?: HOP_OPTIONS[0], st.custom2, "hop-2"),
                Triple(HOP_OPTIONS.firstOrNull { it.id == st.hop3 } ?: HOP_OPTIONS[0], st.custom3, "hop-3"),
            ).filter { it.first.kind != Kind.NONE }

            if (specs.isEmpty()) {
                _state.update { it.copy(busy = false, statusText = "حداقل یک پل را انتخاب کنید") }
                return@withContext null
            }

            val outbounds = JSONArray()
            val chainLabels = mutableListOf<String>()
            var prevTag: String? = null

            for ((opt, custom, tag) in specs) {
                val res = outboundFromOption(opt, tag, custom, prevTag, pool, usedHosts) ?: continue
                outbounds.put(res.first)
                chainLabels.add(res.second)
                prevTag = tag
            }

            if (prevTag == null) {
                _state.update { it.copy(busy = false, statusText = "نودی برای ساخت زنجیره در دسترس نبود؛ استخر را بروزرسانی کنید") }
                return@withContext null
            }

            val exitTag = prevTag
            outbounds.put(JSONObject().put("tag", "direct").put("protocol", "freedom"))
            outbounds.put(JSONObject().put("tag", "blocked").put("protocol", "blackhole"))
            outbounds.put(JSONObject().put("tag", "dns-out").put("protocol", "dns"))

            val json = JSONObject()
            json.put("log", JSONObject().put("loglevel", "warning"))
            json.put("inbounds", JSONArray()
                .put(JSONObject().apply {
                    put("port", localPort)
                    put("listen", "127.0.0.1")
                    put("protocol", "mixed")
                    put("tag", "socks")
                    put("settings", JSONObject().put("auth", "noauth").put("udp", true))
                    put("sniffing", JSONObject().put("enabled", true).put("destOverride", JSONArray().put("http").put("tls").put("fakedns")))
                })
                .put(JSONObject().apply {
                    put("port", localPort + 10000)
                    put("listen", "127.0.0.1")
                    put("protocol", "http")
                    put("tag", "http")
                })
            )
            json.put("outbounds", outbounds)

            val dnsServers = JSONArray()
            val userDns = SmartDnsManager.activeDohOrIp(context)
            if (!userDns.isNullOrBlank()) {
                dnsServers.put(JSONObject().put("address", userDns).put("tag", "smart-dns"))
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
            json.put("fakedns", JSONArray().put(JSONObject().put("ipPool", "198.18.0.0/15").put("poolSize", 65535)))

            val rules = JSONArray()
            rules.put(JSONObject().put("type", "field").put("port", 53).put("outboundTag", "dns-out"))
            rules.put(JSONObject().put("type", "field").put("inboundTag", JSONArray().put("sanction-tunnel-dns").put("smart-dns")).put("outboundTag", exitTag))
            if (DefaultSanctionShield.enabled) {
                rules.put(JSONObject().put("type", "field").put("domain", DefaultSanctionShield.xrayDomainMatchersJson()).put("outboundTag", exitTag))
            }
            rules.put(JSONObject().put("type", "field").put("domain", JSONArray().put("geosite:category-ir").put("regexp:.*\\.ir$")).put("outboundTag", "direct"))
            rules.put(JSONObject().put("type", "field").put("port", "0-65535").put("outboundTag", exitTag))
            json.put("routing", JSONObject().put("domainStrategy", "AsIs").put("rules", rules))

            val routeSummary = chainLabels.joinToString("  →  ")
            _state.update { it.copy(busy = false, statusText = "زنجیره آماده (${chainLabels.size} پل): $routeSummary") }
            json.toString()
        } catch (e: Exception) {
            _state.update { it.copy(busy = false, statusText = "خطا در ساخت زنجیره: ${e.javaClass.simpleName}") }
            null
        }
    }
}
