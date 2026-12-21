package com.mlmvpn.scanner.engines.dns

import android.content.Context
import androidx.preference.PreferenceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Smart DNS Hub («مرکز هوشمند DNS — ایرانی، ضدتحریم و جهانی + جفت‌سازی با فیلترشکن») — Parseh v4.0.
 *
 * Lets the user:
 *  - Browse curated top DNS providers across 3 categories: Iranian Fast, Anti-Sanction, Global Encrypted.
 *  - Add a custom DNS IP / DoH endpoint.
 *  - Measure real TCP latency across every provider in parallel.
 *  - Pair ANY DNS profile with either `DNS_ONLY` (no foreign VPN hop) OR a specific Parseh VPN engine.
 */
object SmartDnsManager {

    private const val PREF_ACTIVE_ID = "parseh_smart_dns_active_id_v1"
    private const val PREF_CUSTOM_IP = "parseh_smart_dns_custom_ip_v1"
    private const val PREF_CUSTOM_DOH = "parseh_smart_dns_custom_doh_v1"
    private const val PREF_PAIRED_ENGINE = "parseh_smart_dns_paired_engine_v1"
    private const val PREF_ENABLED = "parseh_smart_dns_enabled_v1"

    enum class Category(val id: String, val labelFa: String) {
        ANTISANCTION("sanction", "ضدتحریم ایران"),
        GLOBAL("global", "برترین‌های جهان"),
        IRAN("iran", "سریع ایرانی"),
        CUSTOM("custom", "دلخواه من"),
    }

    data class DnsPreset(
        val id: String,
        val nameFa: String,
        val category: Category,
        val primaryIp: String,
        val secondaryIp: String,
        val dohUrl: String = "",
        val badge: String,
        val descFa: String,
    )

    data class PairOption(val id: String, val labelFa: String)

    val PAIR_OPTIONS: List<PairOption> = listOf(
        PairOption("dns_only", "فقط DNS (بدون اتصال فیلترشکن)"),
        PairOption("parseh_matrix", "همراه با ماتریس آزاد پرسه (Reality / Hy2)"),
        PairOption("mami", "همراه با مامی (۶ روش هوشمند)"),
        PairOption("direct_dpi", "همراه با اتصال مستقیم Anti-DPI / ByeDPI"),
        PairOption("cf_bypass", "همراه با سپر کلودفلر"),
        PairOption("argo", "همراه با آرگو VPN"),
        PairOption("nodes", "همراه با V2Ray / Xray"),
        PairOption("psiphon", "همراه با سایفون"),
        PairOption("tor", "همراه با تور"),
        PairOption("geph", "همراه با گف ۵"),
        PairOption("warp", "همراه با وارپ (1.1.1.1)"),
        PairOption("multi_hop", "همراه با زنجیره چندپل (۲پل / ۳پل)"),
    )

    val PRESETS: List<DnsPreset> = listOf(
        // Anti-Sanction
        DnsPreset("shecan", "شکن (Shecan)", Category.ANTISANCTION, "178.22.122.100", "185.51.200.2", "https://free.shecan.ir/dns-query", "ANTI-SANCTION", "محبوب‌ترین ضدتحریم رایگان برای برنامه‌نویسان، استور و AI"),
        DnsPreset("403", "۴۰۳ آنلاین (403.online)", Category.ANTISANCTION, "10.202.10.202", "10.202.10.102", "https://dns.403.online/dns-query", "DEV & GAMING", "مناسب داکر، گیت‌هاب، پلی‌استور و ابزارهای توسعه"),
        DnsPreset("electro", "الکترو (Electro)", Category.ANTISANCTION, "78.157.42.100", "78.157.42.101", "https://dns.electrotm.org/dns-query", "LOW PING", "بهینه برای گیم، کاهش پینگ و عبور از تحریم بازی‌ها"),
        DnsPreset("radar", "رادار گیم (Radar)", Category.ANTISANCTION, "10.202.10.10", "10.202.10.11", "", "GAMING", "DNS اختصاصی گیمینگ و تحریم‌شکن سرورهای بازی"),
        DnsPreset("begzar", "بگذر (Begzar)", Category.ANTISANCTION, "185.55.226.26", "185.55.225.25", "", "FAST", "عبور سریع از تحریم‌های نرم‌افزاری و گیم"),
        DnsPreset("shelter", "شلتر (Shelter)", Category.ANTISANCTION, "91.92.255.24", "91.92.255.160", "", "STABLE", "ضدتحریم پایدار بدون افت سرعت داخلی"),
        DnsPreset("beshkan", "بشکن (Beshkan)", Category.ANTISANCTION, "181.41.194.177", "181.41.194.186", "", "BACKUP", "گزینهٔ پشتیبان برای سرویس‌های تحریمی"),

        // Top Global Encrypted
        DnsPreset("cloudflare", "کلودفلر (Cloudflare 1.1.1.1)", Category.GLOBAL, "1.1.1.1", "1.0.0.1", "https://1.1.1.1/dns-query", "#1 SPEED", "سریع‌ترین DNS جهانی با رمزنگاری کامل DoH"),
        DnsPreset("google", "گوگل (Google 8.8.8.8)", Category.GLOBAL, "8.8.8.8", "8.8.4.4", "https://dns.google/dns-query", "GLOBAL", "پایدارترین DNS عمومی جهان با DoH"),
        DnsPreset("quad9", "کوآد ۹ (Quad9)", Category.GLOBAL, "9.9.9.9", "149.112.112.112", "https://dns.quad9.net/dns-query", "SECURITY", "مسدودسازی بدافزارها و فیشینگ با حریم خصوصی بالا"),
        DnsPreset("adguard", "ادگارد (AdGuard DNS)", Category.GLOBAL, "94.140.14.14", "94.140.15.15", "https://dns.adguard-dns.com/dns-query", "AD-BLOCK", "حذف تبلیغات و ردیاب‌ها روی کل گوشی"),
        DnsPreset("controld", "کنترل دی (Control D)", Category.GLOBAL, "76.76.2.0", "76.76.10.0", "https://freedns.controld.com/p0", "NO-LOG", "سریع، بدون ثبت گزارش، با رمزنگاری DoH"),
        DnsPreset("mullvad", "مولواد (Mullvad DNS)", Category.GLOBAL, "194.242.2.2", "194.242.2.3", "https://dns.mullvad.net/dns-query", "PRIVACY", "حریم خصوصی مطلق با مسدودسازی تبلیغات"),
        DnsPreset("opendns", "سیسکو OpenDNS", Category.GLOBAL, "208.67.222.222", "208.67.220.220", "https://doh.opendns.com/dns-query", "LEGACY", "پشتیبان قابل اعتماد در تمام شبکه‌ها"),

        // Fast Iranian ISP / Anycast
        DnsPreset("shatel", "شاتل (Shatel)", Category.IRAN, "85.15.1.14", "85.15.1.15", "", "IRAN FAST", "پاسخ‌دهی فوری برای سایت‌های داخلی و بانکی"),
        DnsPreset("arvan", "آروان‌کلود (ArvanCloud)", Category.IRAN, "94.232.174.194", "185.143.232.253", "", "CDN IR", "رزولوشن سریع سرویس‌های داخلی و ابری"),
        DnsPreset("parsonline", "پارس‌آنلاین (ParsOnline)", Category.IRAN, "91.99.101.12", "91.99.101.14", "", "IRAN", "مناسب اینترنت ثابت و خطوط ADSL/VDSL"),
        DnsPreset("tci", "مخابرات ایران (TCI)", Category.IRAN, "217.218.127.127", "217.218.155.155", "", "ISP", "DNS داخلی مخابرات با کمترین تأخیر محلی"),
        DnsPreset("asiatech", "آسیاتک (Asiatech)", Category.IRAN, "194.225.62.80", "194.225.62.81", "", "IRAN", "پینگ پایین روی شبکه آسیاتک و داخلی"),
    )

    data class UiState(
        val enabled: Boolean = false,
        val activePresetId: String = "shecan",
        val pairedEngineId: String = "parseh_matrix",
        val customIp: String = "",
        val customDoh: String = "",
        val latencies: Map<String, Int> = emptyMap(),
        val testing: Boolean = false,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    @Volatile private var initialized = false

    private fun syncXrayOverride() {
        val st = _state.value
        com.mlmvpn.scanner.utils.XrayJsonGenerator.smartDnsOverride = if (!st.enabled) {
            null
        } else if (st.activePresetId == "custom" && (st.customIp.isNotBlank() || st.customDoh.isNotBlank())) {
            st.customDoh.ifBlank { st.customIp }
        } else {
            val p = PRESETS.firstOrNull { it.id == st.activePresetId } ?: PRESETS.first()
            p.dohUrl.ifBlank { p.primaryIp }
        }
    }

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val p = PreferenceManager.getDefaultSharedPreferences(context)
        _state.value = UiState(
            enabled = p.getBoolean(PREF_ENABLED, false),
            activePresetId = p.getString(PREF_ACTIVE_ID, "shecan") ?: "shecan",
            pairedEngineId = p.getString(PREF_PAIRED_ENGINE, "parseh_matrix") ?: "parseh_matrix",
            customIp = p.getString(PREF_CUSTOM_IP, "") ?: "",
            customDoh = p.getString(PREF_CUSTOM_DOH, "") ?: "",
            latencies = _state.value.latencies,
        )
        syncXrayOverride()
    }

    fun selectPreset(context: Context, id: String) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putString(PREF_ACTIVE_ID, id)
            .putBoolean(PREF_ENABLED, true)
            .apply()
        _state.update { it.copy(activePresetId = id, enabled = true) }
        syncXrayOverride()
    }

    fun setCustom(context: Context, ip: String, doh: String) {
        val cip = ip.trim()
        val cdoh = doh.trim()
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putString(PREF_CUSTOM_IP, cip)
            .putString(PREF_CUSTOM_DOH, cdoh)
            .putString(PREF_ACTIVE_ID, "custom")
            .putBoolean(PREF_ENABLED, true)
            .apply()
        _state.update { it.copy(customIp = cip, customDoh = cdoh, activePresetId = "custom", enabled = true) }
        syncXrayOverride()
    }

    fun setEnabled(context: Context, on: Boolean) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putBoolean(PREF_ENABLED, on)
            .apply()
        _state.update { it.copy(enabled = on) }
        syncXrayOverride()
    }

    fun setPairedEngine(context: Context, engineId: String) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putString(PREF_PAIRED_ENGINE, engineId)
            .apply()
        _state.update { it.copy(pairedEngineId = engineId) }
    }

    fun activeDns(context: Context): DnsPreset {
        init(context)
        val st = _state.value
        if (st.activePresetId == "custom" && (st.customIp.isNotBlank() || st.customDoh.isNotBlank())) {
            return DnsPreset(
                id = "custom",
                nameFa = "DNS دلخواه کاربر",
                category = Category.CUSTOM,
                primaryIp = st.customIp.ifBlank { "1.1.1.1" },
                secondaryIp = "1.0.0.1",
                dohUrl = st.customDoh,
                badge = "CUSTOM",
                descFa = st.customDoh.ifBlank { st.customIp },
            )
        }
        return PRESETS.firstOrNull { it.id == st.activePresetId } ?: PRESETS.first()
    }

    fun activeDohOrIp(context: Context): String? {
        init(context)
        if (!_state.value.enabled) return null
        val d = activeDns(context)
        return d.dohUrl.ifBlank { d.primaryIp }.takeIf { it.isNotBlank() }
    }

    fun activePairEngine(context: Context): String {
        init(context)
        return _state.value.pairedEngineId
    }

    /** Measures real TCP:53/443 reachability & latency for every curated DNS provider. */
    suspend fun benchmarkAll() = withContext(Dispatchers.IO) {
        _state.update { it.copy(testing = true) }
        val results = LinkedHashMap<String, Int>()
        for (chunk in PRESETS.chunked(6)) {
            val hits = coroutineScope {
                chunk.map { p ->
                    async {
                        val port = if (p.dohUrl.startsWith("https://")) 443 else 53
                        val t0 = System.currentTimeMillis()
                        val ok = try {
                            Socket().use { s -> s.connect(InetSocketAddress(p.primaryIp, port), 1600) }
                            true
                        } catch (_: Exception) {
                            try {
                                Socket().use { s -> s.connect(InetSocketAddress(p.primaryIp, 53), 1200) }
                                true
                            } catch (_: Exception) { false }
                        }
                        if (ok) p.id to (System.currentTimeMillis() - t0).toInt().coerceAtLeast(1) else p.id to -1
                    }
                }.awaitAll()
            }
            hits.forEach { (id, ms) -> results[id] = ms }
        }
        _state.update { it.copy(testing = false, latencies = results) }
    }
}
