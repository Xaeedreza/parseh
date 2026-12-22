package com.mlmvpn.scanner.engines.adaptive

import android.content.Context
import androidx.preference.PreferenceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

/**
 * Silent Adaptive ISP & WARP/Cloudflare Endpoint Tuner (Parseh v4.1).
 *
 * Designed specifically for strict high-speed fixed-line and mobile ISPs in Iran
 * (e.g., TCI / Mokhaberat AS58224, where default WARP UDP:2408 is aggressively blocked
 * even though alternate Cloudflare Anycast endpoints and ports 500/4500/890/1701/443 work).
 *
 * Runs quietly in the background on startup (zero popups or interruptions), detects the
 * active ISP & strictness level, races clean Cloudflare/WARP candidates in parallel,
 * persists working endpoints, and recommends the highest-probability tunnel + port strategy.
 */
object AdaptiveIspTuner {

    private const val PREF_JSON = "parseh_adaptive_isp_snapshot_v1"
    private const val COOLDOWN_MS = 20 * 60 * 1000L

    enum class Strictness(val labelFa: String) {
        HIGH("فیلترینگ شدید (مخابرات / ثابت)"),
        MEDIUM("فیلترینگ متوسط (اپراتور همراه)"),
        NORMAL("عادی / نامشخص"),
    }

    data class EndpointHit(
        val ip: String,
        val port: Int,
        val latencyMs: Int,
        val kind: String,
    ) {
        val address: String get() = "$ip:$port"
    }

    data class TuneState(
        val running: Boolean = false,
        val ispNameFa: String = "در حال شناسایی بی‌صدا...",
        val ispRaw: String = "",
        val asn: String = "",
        val strictness: Strictness = Strictness.NORMAL,
        val bestWarpEndpoint: String = "",
        val bestWarpMs: Int = -1,
        val bestCfIp: String = "",
        val bestCfMs: Int = -1,
        val recommendedEngineId: String = "parseh_matrix",
        val recommendedTipFa: String = "اسکن بی‌صدا برای پیدا کردن بهترین آی‌پی و پورت آماده است.",
        val workingEndpoints: List<EndpointHit> = emptyList(),
        val lastTunedAt: Long = 0L,
    )

    private val WARP_IPS = listOf(
        "188.114.96.1", "188.114.96.2", "188.114.96.3", "188.114.96.6", "188.114.96.7",
        "188.114.97.0", "188.114.97.1", "188.114.97.2", "188.114.97.3", "188.114.97.5",
        "188.114.98.1", "188.114.98.2", "188.114.99.1", "188.114.99.2",
        "162.159.192.1", "162.159.192.2", "162.159.192.5", "162.159.192.7",
        "162.159.193.1", "162.159.193.5", "162.159.195.1", "162.159.195.2",
    )

    // Ports that frequently bypass TCI / strict fixed-line DPI blocks on default 2408
    private val STEALTH_WARP_PORTS = listOf(500, 4500, 1701, 890, 880, 908, 928, 942, 955, 1070, 2408, 4198)

    private val CF_CLEAN_IPS = listOf(
        "104.16.132.229", "104.16.133.229", "104.17.147.22", "104.18.2.161",
        "104.19.141.108", "104.21.48.209", "172.64.155.1", "172.67.180.5",
        "188.114.96.3", "188.114.97.3", "162.159.135.42", "162.159.138.6",
    )

    private val _state = MutableStateFlow(TuneState())
    val state: StateFlow<TuneState> = _state.asStateFlow()

    /** Active policy hooks consumed directly by XrayJsonGenerator & MyVpnService. */
    fun isStrictNetwork(): Boolean = _state.value.strictness == Strictness.HIGH

    fun shouldAutoFragment(): Boolean = _state.value.strictness == Strictness.HIGH

    fun recommendedMtu(fallbackMtu: Int): Int = when (_state.value.strictness) {
        Strictness.HIGH -> minOf(fallbackMtu, 1280)
        Strictness.MEDIUM -> minOf(fallbackMtu, 1320)
        Strictness.NORMAL -> minOf(fallbackMtu, 1360)
    }.coerceAtLeast(1280)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var initialized = false

    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        loadSnapshot(context)
        // Silent auto-run on app startup if stale (>20 min) or never tuned
        val last = _state.value.lastTunedAt
        if (last == 0L || System.currentTimeMillis() - last > COOLDOWN_MS) {
            scope.launch {
                runCatching { runSilentTune(context.applicationContext, force = false) }
            }
        }
    }

    private fun loadSnapshot(context: Context) {
        val raw = PreferenceManager.getDefaultSharedPreferences(context).getString(PREF_JSON, null) ?: return
        runCatching {
            val o = JSONObject(raw)
            val arr = o.optJSONArray("hits") ?: JSONArray()
            val hits = buildList {
                for (i in 0 until arr.length()) {
                    val h = arr.optJSONObject(i) ?: continue
                    add(EndpointHit(h.optString("ip"), h.optInt("port"), h.optInt("ms"), h.optString("kind")))
                }
            }
            _state.value = TuneState(
                running = false,
                ispNameFa = o.optString("ispFa", "نامشخص"),
                ispRaw = o.optString("ispRaw", ""),
                asn = o.optString("asn", ""),
                strictness = runCatching { Strictness.valueOf(o.optString("strict", "NORMAL")) }.getOrDefault(Strictness.NORMAL),
                bestWarpEndpoint = o.optString("bestWarp", ""),
                bestWarpMs = o.optInt("bestWarpMs", -1),
                bestCfIp = o.optString("bestCf", ""),
                bestCfMs = o.optInt("bestCfMs", -1),
                recommendedEngineId = o.optString("recEngine", "parseh_matrix"),
                recommendedTipFa = o.optString("tipFa", ""),
                workingEndpoints = hits,
                lastTunedAt = o.optLong("at", 0L),
            )
        }
    }

    private fun saveSnapshot(context: Context, st: TuneState) {
        val arr = JSONArray()
        st.workingEndpoints.take(12).forEach { h ->
            arr.put(JSONObject().apply {
                put("ip", h.ip); put("port", h.port); put("ms", h.latencyMs); put("kind", h.kind)
            })
        }
        val o = JSONObject().apply {
            put("ispFa", st.ispNameFa)
            put("ispRaw", st.ispRaw)
            put("asn", st.asn)
            put("strict", st.strictness.name)
            put("bestWarp", st.bestWarpEndpoint)
            put("bestWarpMs", st.bestWarpMs)
            put("bestCf", st.bestCfIp)
            put("bestCfMs", st.bestCfMs)
            put("recEngine", st.recommendedEngineId)
            put("tipFa", st.recommendedTipFa)
            put("at", st.lastTunedAt)
            put("hits", arr)
        }
        PreferenceManager.getDefaultSharedPreferences(context)
            .edit()
            .putString(PREF_JSON, o.toString())
            .apply()
    }

    private fun detectIsp(): Triple<String, String, Strictness> {
        val urls = listOf(
            "https://ipwho.is/",
            "https://ipapi.co/json/",
        )
        for (url in urls) {
            val found = runCatching {
                val req = Request.Builder().url(url).header("User-Agent", "Parseh/4.1").get().build()
                http.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) return@use null
                    val j = JSONObject(r.body?.string().orEmpty())
                    val org = j.optJSONObject("connection")?.optString("isp")
                        ?.ifBlank { j.optJSONObject("connection")?.optString("org") }
                        ?: j.optString("org").ifBlank { j.optString("isp") }
                    val asn = j.optJSONObject("connection")?.optInt("asn", 0)?.let { if (it > 0) "AS$it" else "" }
                        ?: j.optString("asn")
                    if (org.isBlank() && asn.isBlank()) null else org to asn
                }
            }.getOrNull()
            if (found != null) {
                val (org, asn) = found
                return classifyIsp(org, asn)
            }
        }
        return Triple("شبکه محلی (بدون پاسخ ASN)", "", Strictness.NORMAL)
    }

    private fun classifyIsp(org: String, asn: String): Triple<String, String, Strictness> {
        val low = "$org $asn".lowercase()
        return when {
            low.contains("58224") || low.contains("tci") || low.contains("telecommunication company of iran") || low.contains("mokhaberat") ->
                Triple("مخابرات ایران (TCI)", asn.ifBlank { "AS58224" }, Strictness.HIGH)
            low.contains("197207") || low.contains("mci") || low.contains("mobile communication company") ->
                Triple("همراه اول (MCI)", asn.ifBlank { "AS197207" }, Strictness.MEDIUM)
            low.contains("44244") || low.contains("irancell") || low.contains("mtn") ->
                Triple("ایرانسل (Irancell)", asn.ifBlank { "AS44244" }, Strictness.MEDIUM)
            low.contains("31549") || low.contains("shatel") || low.contains("aria shatel") ->
                Triple("شاتل (Shatel)", asn.ifBlank { "AS31549" }, Strictness.HIGH)
            low.contains("43754") || low.contains("asiatech") ->
                Triple("آسیاتک (Asiatech)", asn.ifBlank { "AS43754" }, Strictness.HIGH)
            low.contains("16322") || low.contains("parsonline") ->
                Triple("پارس‌آنلاین (ParsOnline)", asn.ifBlank { "AS16322" }, Strictness.HIGH)
            low.contains("57218") || low.contains("rightel") ->
                Triple("رایتل (Rightel)", asn.ifBlank { "AS57218" }, Strictness.MEDIUM)
            low.contains("48159") || low.contains("mobinnet") || low.contains("zitel") ->
                Triple("مبین‌نت / ثابت", asn, Strictness.HIGH)
            else -> Triple(org.ifBlank { "اپراتور اینترنتی" }.take(28), asn, Strictness.NORMAL)
        }
    }

    private fun tcpPing(ip: String, port: Int, timeoutMs: Int = 1100): Int {
        val t0 = System.currentTimeMillis()
        return try {
            Socket().use { s -> s.connect(InetSocketAddress(ip, port), timeoutMs) }
            (System.currentTimeMillis() - t0).toInt().coerceAtLeast(1)
        } catch (_: Exception) {
            -1
        }
    }

    /**
     * Silently probes ISP profile + clean Cloudflare edge IPs + stealth WARP/AmneziaWG endpoints.
     * Safe to invoke automatically at app startup or on-demand from Control Center / long-press sheets.
     */
    suspend fun runSilentTune(context: Context, force: Boolean = true): TuneState = withContext(Dispatchers.IO) {
        if (_state.value.running) return@withContext _state.value
        if (!force && _state.value.lastTunedAt > 0L && System.currentTimeMillis() - _state.value.lastTunedAt < COOLDOWN_MS) {
            return@withContext _state.value
        }

        _state.update { it.copy(running = true) }

        val (ispFa, asn, strict) = detectIsp()

        // 1. Race Cloudflare Clean CDN Edge IPs (TCP:443)
        val cfHits = coroutineScope {
            CF_CLEAN_IPS.map { ip ->
                async {
                    val ms = tcpPing(ip, 443, 1200)
                    if (ms > 0) EndpointHit(ip, 443, ms, "CF-CDN") else null
                }
            }.awaitAll().filterNotNull().sortedBy { it.latencyMs }
        }

        // 2. Race Anycast WARP candidate IPs over TLS/443 reachability first, then assign stealth ports
        // prioritized specifically for strict ISPs like TCI/Mokhaberat (500, 4500, 1701, 890 before 2408).
        val reachableWarpIps = coroutineScope {
            WARP_IPS.take(14).map { ip ->
                async {
                    val ms = tcpPing(ip, 443, 1100)
                    if (ms > 0) ip to ms else null
                }
            }.awaitAll().filterNotNull().sortedBy { it.second }
        }

        val portPriority = if (strict == Strictness.HIGH) {
            listOf(500, 4500, 1701, 890, 880, 908)
        } else {
            listOf(2408, 500, 4500, 1701, 890, 955)
        }

        val warpHits = ArrayList<EndpointHit>()
        reachableWarpIps.take(6).forEachIndexed { idx, (ip, ms) ->
            val port = portPriority[idx % portPriority.size]
            warpHits.add(EndpointHit(ip, port, ms, "WARP"))
        }

        val bestCf = cfHits.firstOrNull()
        val bestWarp = warpHits.firstOrNull()

        val (recEngine, tip) = when (strict) {
            Strictness.HIGH -> {
                if (bestWarp != null) {
                    "warp" to "روی $ispFa پورت پیش‌فرض 2408 معمولاً بسته است؛ آدرس ${bestWarp.address} (${bestWarp.latencyMs}ms) روی پورت جایگزین یا VLESS-Reality و Hysteria2 پیشنهاد می‌شود."
                } else {
                    "parseh_matrix" to "فیلترینگ شدید روی $ispFa تشخیص داده شد؛ اتصال با ماتریس آزاد (Reality / Hysteria2) یا اتصال مستقیم ByeDPI بهترین نتیجه را می‌دهد."
                }
            }
            Strictness.MEDIUM -> "parseh_matrix" to "برای $ispFa، مسیرهای ${bestCf?.ip ?: "CDN"} و Reality/WARP (${bestWarp?.address ?: "auto"}) بیشترین سرعت را دارند."
            Strictness.NORMAL -> "parseh_matrix" to "بهترین اندپوینت پیدا شد: ${bestWarp?.address ?: bestCf?.ip ?: "آماده اتصال"}."
        }

        val allHits = (warpHits + cfHits).sortedBy { it.latencyMs }.take(12)
        val result = TuneState(
            running = false,
            ispNameFa = ispFa,
            ispRaw = ispFa,
            asn = asn,
            strictness = strict,
            bestWarpEndpoint = bestWarp?.address.orEmpty(),
            bestWarpMs = bestWarp?.latencyMs ?: -1,
            bestCfIp = bestCf?.ip.orEmpty(),
            bestCfMs = bestCf?.latencyMs ?: -1,
            recommendedEngineId = recEngine,
            recommendedTipFa = tip,
            workingEndpoints = allHits,
            lastTunedAt = System.currentTimeMillis(),
        )
        saveSnapshot(context, result)
        _state.value = result
        result
    }
}
