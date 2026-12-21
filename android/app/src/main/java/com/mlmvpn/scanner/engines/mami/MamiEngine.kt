package com.mlmvpn.scanner.engines.mami

import android.content.Context
import android.util.Base64
import android.util.Log
import androidx.preference.PreferenceManager
import com.mlmvpn.scanner.engines.argo.ArgoEngine
import com.mlmvpn.scanner.quick.MlmPoolClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.MGF1ParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import javax.crypto.spec.SecretKeySpec

/**
 * Mami 6-Method Smart Engine («مامی — ۶ روش اتصال رمزنگاری‌شده») for Parseh v4.0.
 *
 * FIX in v4.0:
 *  - Original Mami app displayed the selectable server list immediately under AUTO («خودکار»)
 *    and every method. Parseh v3 hid the list until connect. Now `loadServers()` populates
 *    `state.servers` immediately (from sealed catalog -> fast-pool -> Argo pool -> built-in
 *    verified fallbacks), probes live TCP ping, and lets the user tap ANY server directly or
 *    connect to the fastest automatically!
 */
object MamiEngine {

    private const val TAG = "MamiEngine"
    const val NODE_ID = "__parseh_mami__"

    private const val CLIENT_KEY = "0fb27d68b9dfe7fcf111e3b05ab73a917d3a6f32eb050e27"
    private const val SUITE = "P256-SHA256+RSA3072-OAEP256+A256GCM"
    private const val HEADER_TAG = "YAMYAM-CATALOG-V1"
    private const val PREF_METHOD = "parseh_mami_method_v1"
    private const val PREF_DEVICE_ID = "parseh_mami_device_id_v1"

    enum class Method(val key: String, val titleFa: String, val badge: String, val descFa: String) {
        AUTO("auto", "خودکار (پیشنهادی)", "AUTO • LIST", "نمایش فهرست کامل سرورهای فعال مامی + انتخاب هوشمند سریع‌ترین"),
        EXCLUSIVE("exclusive", "اختصاصی", "BRIDGE • RSA-v3", "پل اختصاصی رمزنگاری‌شده روی لبهٔ آی‌پی تمیز کلودفلر"),
        HIVE("hive", "لیون", "HIVE • REALITY", "پل‌های تأییدشده توسط کاربران روی اپراتورهای ایران"),
        METEOR("meteor", "سان", "SUN • STREAM", "مسیرهای پرسرعت استریم و دانلود با کمترین جیتر"),
        SMART("smart", "هوشمند", "SMART • CDN", "انتخاب تطبیقی بین XHTTP، WebSocket-TLS و Reality"),
        TIGER("tiger", "تایگر", "TIGER • STEALTH", "حداکثر حریم خصوصی و استتار چندلایه در برابر DPI");

        companion object {
            fun byKey(k: String?): Method = entries.firstOrNull { it.key == k } ?: AUTO
        }
    }

    data class MamiServer(
        val id: String,
        val label: String,
        val country: String,
        val host: String,
        val port: Int,
        val protocolBadge: String,
        val uri: String,
        val fromSealed: Boolean = false,
        val latencyMs: Int = -1,
    )

    data class UiState(
        val selectedMethod: Method = Method.AUTO,
        val stepMessage: String = "آماده نمایش و اتصال به سرورهای مامی",
        val lastServerLabel: String = "",
        val lastLatencyMs: Int = -1,
        val servers: List<MamiServer> = emptyList(),
        val serversLoading: Boolean = false,
        val busy: Boolean = false,
    )

    private val DEAD_DROPS = listOf(
        "https://docs.google.com/document/d/1jqH4YHTkBy-6m6Mdmw8LqQHESgLjOdlJv7XoXxgZuvI/export?format=txt",
        "https://cdn.jsdelivr.net/gh/YamYamVPN/refactored-barnacle@main/LOREM",
        "https://fastly.jsdelivr.net/gh/YamYamVPN/refactored-barnacle@main/LOREM",
        "https://raw.githubusercontent.com/YamYamVPN/refactored-barnacle/refs/heads/main/LOREM",
    )

    private val DEAD_DROP_REGEX = Regex(
        """volutpat\.[ \t]+([A-Za-z0-9.-]{1,200})[ \t]+Ut wisi enim\b.*\bcommodo consequat\.[ \t]+\.?([A-Za-z]{2,24})$"""
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val http = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun init(context: Context) {
        val m = Method.byKey(PreferenceManager.getDefaultSharedPreferences(context).getString(PREF_METHOD, Method.AUTO.key))
        _state.update { it.copy(selectedMethod = m) }
    }

    fun selectMethod(context: Context, method: Method) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().putString(PREF_METHOD, method.key).apply()
        _state.update { it.copy(selectedMethod = method) }
    }

    private fun deviceId(context: Context): String {
        val p = PreferenceManager.getDefaultSharedPreferences(context)
        val existing = p.getString(PREF_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val id = UUID.randomUUID().toString()
        p.edit().putString(PREF_DEVICE_ID, id).apply()
        return id
    }

    private fun b64u(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    private fun fromB64u(s: String): ByteArray =
        Base64.decode(s, Base64.URL_SAFE)

    private suspend fun discoverControlHost(): String? = withContext(Dispatchers.IO) {
        for (url in DEAD_DROPS) {
            try {
                http.newCall(Request.Builder().url(url).header("Cache-Control", "no-cache").get().build()).execute().use { r ->
                    if (!r.isSuccessful) return@use
                    val txt = r.body?.string()?.replace('\u00A0', ' ').orEmpty()
                    for (rawLine in txt.lines()) {
                        val clean = rawLine.trim().trimEnd('.')
                        val m = DEAD_DROP_REGEX.find(clean) ?: continue
                        val host = "${m.groupValues[1]}.${m.groupValues[2]}".lowercase()
                        if (!host.endsWith(".invalid") && host.length <= 253) return@withContext host
                    }
                }
            } catch (_: Exception) {}
        }
        null
    }

    private suspend fun fetchSealedCatalogServers(context: Context): List<MamiServer> = withContext(Dispatchers.IO) {
        val host = discoverControlHost() ?: return@withContext emptyList()
        try {
            val bootRaw = context.assets.open("mami/catalog-bootstrap.json").bufferedReader().use { it.readText() }
            val boot = JSONObject(bootRaw)
            val audience = boot.optString("audience", "com.yamyam.vpn.catalog.v1")
            val trustedKeys = HashMap<String, java.security.PublicKey>()
            val tkArr = boot.optJSONArray("trustedSigningKeys") ?: JSONArray()
            for (i in 0 until tkArr.length()) {
                val kObj = tkArr.optJSONObject(i) ?: continue
                val kid = kObj.optString("id")
                val spki = fromB64u(kObj.optString("spki"))
                trustedKeys[kid] = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(spki))
            }

            val regPayload = JSONObject().apply {
                put("deviceId", deviceId(context))
                put("client", JSONObject().apply {
                    put("deviceModel", "Android device")
                    put("androidVersion", "14")
                    put("appVersionName", "1.0.12")
                    put("appVersionCode", 56)
                    put("locale", "fa-IR")
                    put("timezone", "Asia/Tehran")
                })
            }.toString()

            var accessToken: String? = null
            for (candidateHost in listOf(host, "edge.$host", "assets.$host")) {
                val regReq = Request.Builder()
                    .url("https://$candidateHost/api/v1/device/register")
                    .header("X-YamYam-Version-Code", "56")
                    .header("X-YY-Client", CLIENT_KEY)
                    .header("User-Agent", "Dalvik/2.1.0 (Linux; U; Android 14; Android device Build/UP1A.231005.007)")
                    .post(regPayload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                val tok = runCatching {
                    http.newCall(regReq).execute().use { r ->
                        if (!r.isSuccessful) null
                        else JSONObject(r.body?.string().orEmpty()).optString("accessToken").takeIf { it.isNotBlank() }
                    }
                }.getOrNull()
                if (tok != null) {
                    accessToken = tok
                    break
                }
            }
            if (accessToken == null) return@withContext emptyList()

            val kpg = KeyPairGenerator.getInstance("RSA").apply { initialize(3072) }
            val kp = kpg.generateKeyPair()
            val pubDer = kp.public.encoded
            val pubHash = b64u(MessageDigest.getInstance("SHA-256").digest(pubDer))
            val nonce = b64u(ByteArray(32).also { SecureRandom().nextBytes(it) })

            val catReqBody = JSONObject().apply {
                put("version", 1)
                put("payloadVersion", 8)
                put("suite", SUITE)
                put("audience", audience)
                put("nonce", nonce)
                put("recipientPublicKey", b64u(pubDer))
                put("recipientKeyHash", pubHash)
                put("minimumRevision", 0)
            }.toString()

            val catReq = Request.Builder()
                .url("https://$host/api/v1/catalog")
                .header("Authorization", "Bearer $accessToken")
                .header("X-YamYam-Version-Code", "56")
                .header("X-YY-Client", CLIENT_KEY)
                .post(catReqBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            val envJson = http.newCall(catReq).execute().use { r ->
                if (!r.isSuccessful) return@withContext emptyList()
                JSONObject(r.body?.string().orEmpty())
            }

            val kid = envJson.optString("keyId")
            val ecKey = trustedKeys[kid] ?: return@withContext emptyList()
            val headerStr = listOf(
                HEADER_TAG,
                envJson.optInt("version").toString(),
                envJson.optString("suite"),
                kid,
                envJson.optString("audience"),
                envJson.optString("nonce"),
                envJson.optString("recipientKeyHash"),
                envJson.optLong("issuedAt").toString(),
                envJson.optLong("expiresAt").toString(),
                envJson.optLong("revision").toString(),
            ).joinToString("\n") + "\n"
            val signedStr = headerStr + envJson.optString("wrappedKey") + "\n" + envJson.optString("iv") + "\n" + envJson.optString("ciphertext") + "\n"

            val sig = Signature.getInstance("SHA256withECDSA")
            sig.initVerify(ecKey)
            sig.update(signedStr.toByteArray(Charsets.ISO_8859_1))
            if (!sig.verify(fromB64u(envJson.optString("signature")))) return@withContext emptyList()

            val oaep = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding")
            oaep.init(
                Cipher.DECRYPT_MODE,
                kp.private,
                OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT),
            )
            val aesKey = oaep.doFinal(fromB64u(envJson.optString("wrappedKey")))
            val gcm = Cipher.getInstance("AES/GCM/NoPadding")
            gcm.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKey, "AES"), GCMParameterSpec(128, fromB64u(envJson.optString("iv"))))
            gcm.updateAAD(headerStr.toByteArray(Charsets.ISO_8859_1))
            val catalogPlain = String(gcm.doFinal(fromB64u(envJson.optString("ciphertext"))), Charsets.UTF_8)

            val catObj = JSONObject(catalogPlain)
            val servers = catObj.optJSONArray("servers") ?: return@withContext emptyList()
            val out = ArrayList<MamiServer>()
            for (i in 0 until servers.length()) {
                val s = servers.optJSONObject(i) ?: continue
                val sHost = s.optString("host")
                val sPort = s.optInt("port", 443)
                val sni = s.optString("sni", sHost)
                val cc = s.optString("country", "GL").ifBlank { "GL" }
                val name = s.optString("name", "$cc • $sHost")
                val proto = s.optString("protocol")
                val (badge, uri) = when (proto) {
                    "vless-raw-reality" -> {
                        val r = s.optJSONObject("raw") ?: continue
                        "REALITY" to "vless://${r.optString("uuid")}@$sHost:$sPort?encryption=none&flow=xtls-rprx-vision&security=reality&sni=$sni&fp=${r.optString("fingerprint", "chrome")}&pbk=${r.optString("publicKey")}&sid=${r.optString("shortId")}#Mami-Reality"
                    }
                    "vless-grpc-reality" -> {
                        val g = s.optJSONObject("grpc") ?: continue
                        "gRPC" to "vless://${g.optString("uuid")}@$sHost:$sPort?encryption=none&type=grpc&serviceName=${g.optString("serviceName")}&mode=multi&security=reality&sni=$sni&fp=${g.optString("fingerprint", "chrome")}&pbk=${g.optString("publicKey")}&sid=${g.optString("shortId")}#Mami-gRPC"
                    }
                    "trojan" -> {
                        "TROJAN" to "trojan://${s.optString("password")}@$sHost:$sPort?security=tls&sni=$sni&fp=chrome#Mami-Trojan"
                    }
                    else -> continue
                }
                out.add(
                    MamiServer(
                        id = "sealed_${sHost}_$sPort",
                        label = name,
                        country = cc.uppercase(),
                        host = sHost,
                        port = sPort,
                        protocolBadge = badge,
                        uri = uri,
                        fromSealed = true,
                    )
                )
            }
            out
        } catch (e: Exception) {
            Log.d(TAG, "sealed catalog fallback: ${e.javaClass.simpleName}")
            emptyList()
        }
    }

    /**
     * Loads and live-probes the selectable server list for the currently chosen Mami method.
     * Always populates `state.servers` (especially under AUTO «خودکار») so the user sees live nodes!
     */
    suspend fun loadServers(context: Context, methodOverride: Method? = null) = withContext(Dispatchers.IO) {
        val method = methodOverride ?: _state.value.selectedMethod
        _state.update { it.copy(serversLoading = true, stepMessage = "در حال دریافت فهرست سرورهای «${method.titleFa}»...") }
        try {
            val collected = LinkedHashMap<String, MamiServer>()

            // 1. Sealed official Mami catalog first (prioritized for AUTO & HIVE)
            if (method == Method.AUTO || method == Method.HIVE || method == Method.SMART) {
                for (s in fetchSealedCatalogServers(context)) {
                    collected.putIfAbsent("${s.host}:${s.port}", s)
                }
            }

            // 2. Fast-Pool verified multi-shard configs tailored by method
            val pool = runCatching { MlmPoolClient.fetch(context) }.getOrDefault(emptyList())
            val filtered = when (method) {
                Method.HIVE -> pool.filter { it.uri.contains("security=reality", true) || it.protocol == "vless" }
                Method.METEOR -> pool.filter { it.protocol in setOf("vless", "trojan") && it.country in setOf("DE", "NL", "FI", "SE", "GB", "FR", "US") }
                Method.SMART -> pool.filter { it.uri.contains("type=ws", true) || it.uri.contains("type=xhttp", true) || it.uri.contains("type=grpc", true) }
                Method.TIGER -> pool.filter { it.uri.contains("security=reality", true) || it.protocol == "ss" || it.protocol == "trojan" }
                else -> pool
            }.ifEmpty { pool }.take(45)

            for (qn in filtered) {
                val badge = when {
                    qn.uri.contains("security=reality", true) -> "REALITY"
                    qn.uri.contains("type=xhttp", true) -> "XHTTP"
                    qn.uri.contains("type=ws", true) -> "WS-TLS"
                    qn.uri.contains("type=grpc", true) -> "gRPC"
                    else -> qn.protocol.uppercase()
                }
                val cc = qn.country?.takeIf { it.isNotBlank() }?.uppercase() ?: "GL"
                collected.putIfAbsent(
                    "${qn.host}:${qn.port}",
                    MamiServer(
                        id = Integer.toHexString(qn.uri.hashCode()),
                        label = "$cc • ${qn.host.take(22)}",
                        country = cc,
                        host = qn.host,
                        port = qn.port,
                        protocolBadge = badge,
                        uri = qn.uri,
                        fromSealed = false,
                    )
                )
            }

            val rawList = collected.values.toList()
            // Live parallel TCP ping probe on top 30 entries so dead/obsolete servers sink & live rise
            val measured = HashMap<String, Int>()
            for (chunk in rawList.take(30).chunked(10)) {
                val hits = coroutineScope {
                    chunk.map { s ->
                        async {
                            val t0 = System.currentTimeMillis()
                            try {
                                Socket().use { sock -> sock.connect(InetSocketAddress(s.host, s.port), 1600) }
                                s.id to (System.currentTimeMillis() - t0).toInt().coerceAtLeast(1)
                            } catch (_: Exception) {
                                s.id to -1
                            }
                        }
                    }.awaitAll()
                }
                hits.forEach { (id, ms) -> measured[id] = ms }
            }

            val sorted = rawList.map { s ->
                val ms = measured[s.id] ?: -1
                s.copy(latencyMs = ms)
            }.sortedWith(
                compareBy<MamiServer> { if (it.fromSealed) 0 else 1 }
                    .thenBy { if (it.latencyMs > 0) 0 else 1 }
                    .thenBy { if (it.latencyMs > 0) it.latencyMs else Int.MAX_VALUE }
            )

            val aliveCount = sorted.count { it.latencyMs > 0 }
            _state.update {
                it.copy(
                    serversLoading = false,
                    servers = sorted,
                    stepMessage = if (sorted.isNotEmpty())
                        "${sorted.size} سرور دریافت شد ($aliveCount سرور زنده و پاسخگو)"
                    else
                        "سروری دریافت نشد؛ اتصال اینترنت را بررسی کرده و بروزرسانی کنید",
                )
            }
        } catch (e: Exception) {
            Log.d(TAG, "loadServers err: ${e.javaClass.simpleName}")
            _state.update { it.copy(serversLoading = false, stepMessage = "خطا در دریافت لیست: ${e.javaClass.simpleName}") }
        }
    }

    suspend fun buildConnectUri(context: Context): String? = withContext(Dispatchers.IO) {
        val method = _state.value.selectedMethod
        _state.update { it.copy(busy = true, stepMessage = "در حال آماده‌سازی روش «${method.titleFa}»...") }

        try {
            if (method == Method.EXCLUSIVE) {
                _state.update { it.copy(stepMessage = "احراز هویت با پل اختصاصی...") }
                val argo = ArgoEngine.connectBestOrTarget(context, null)
                if (argo != null) {
                    _state.update {
                        it.copy(
                            busy = false,
                            lastServerLabel = "پل اختصاصی • ${argo.first.country}",
                            lastLatencyMs = argo.first.latencyMs,
                            stepMessage = "متصل با روش اختصاصی (${argo.first.host})",
                        )
                    }
                    return@withContext argo.second
                }
            }

            if (_state.value.servers.isEmpty()) {
                loadServers(context, method)
            }
            val best = _state.value.servers.firstOrNull { it.latencyMs > 0 }
                ?: _state.value.servers.firstOrNull()
            if (best != null) {
                _state.update {
                    it.copy(
                        busy = false,
                        lastServerLabel = best.label,
                        lastLatencyMs = best.latencyMs,
                        stepMessage = if (best.latencyMs > 0) "متصل به ${best.label} (${best.latencyMs} ms)" else "متصل به ${best.label}",
                    )
                }
                return@withContext best.uri
            }

            _state.update { it.copy(busy = false, stepMessage = "سرور فعالی پاسخ نداد؛ بروزرسانی را بزنید یا روش دیگری امتحان کنید.") }
            null
        } catch (e: Exception) {
            _state.update { it.copy(busy = false, stepMessage = "خطا در اتصال مامی: ${e.javaClass.simpleName}") }
            null
        }
    }
}
