package com.mlmvpn.scanner.ui.home

import android.content.Context
import android.util.Xml
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * VPN-location-aware live Weather & News provider for HarmonyOS Service Cards.
 *
 * When a tunnel is active, resolves the exit node's country/city/coordinates (via ipwho.is /
 * ipapi.co through the local SOCKS/HTTP tunnel when available, otherwise direct), fetches live
 * weather from Open-Meteo (zero API key), and pulls regional headlines from Google News RSS.
 * For example, connecting through a UK exit automatically displays London weather and UK news.
 */
object HarmonyRegionIntel {

    data class NewsItem(
        val title: String,
        val source: String,
        val link: String,
    )

    data class RegionSnapshot(
        val loading: Boolean = false,
        val city: String = "",
        val country: String = "",
        val countryCode: String = "",
        val flag: String = "🌍",
        val tempC: Int? = null,
        val conditionFa: String = "در حال دریافت...",
        val conditionIcon: String = "⛅",
        val windKmh: Int? = null,
        val headlines: List<NewsItem> = emptyList(),
        val viaVpn: Boolean = false,
        val updatedAt: Long = 0L,
        val error: String = "",
    )

    private val _state = MutableStateFlow(RegionSnapshot())
    val state: StateFlow<RegionSnapshot> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var lastRefreshKey = ""
    @Volatile private var lastRefreshAt = 0L

    private fun buildClient(useLocalProxyPort: Int): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(7, TimeUnit.SECONDS)
        if (useLocalProxyPort > 0) {
            builder.proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", useLocalProxyPort + 10000)))
        }
        return builder.build()
    }

    private fun flagFromCountryCode(cc: String): String {
        val clean = cc.uppercase().take(2)
        if (clean.length != 2 || !clean.all { it in 'A'..'Z' }) return "🌍"
        val first = Character.toChars(0x1F1E6 + (clean[0] - 'A'))
        val second = Character.toChars(0x1F1E6 + (clean[1] - 'A'))
        return String(first) + String(second)
    }

    private fun wmoToFaAndIcon(code: Int): Pair<String, String> = when (code) {
        0 -> "آفتابی صاف" to "☀️"
        1, 2 -> "کمی ابری" to "⛅"
        3 -> "ابری" to "☁️"
        45, 48 -> "مه‌آلود" to "🌫️"
        51, 53, 55, 56, 57 -> "نم‌نم باران" to "🌦️"
        61, 63, 65, 66, 67 -> "بارانی" to "🌧️"
        71, 73, 75, 77 -> "برفی" to "❄️"
        80, 81, 82 -> "رگبار باران" to "🌧️"
        85, 86 -> "رگبار برف" to "🌨️"
        95, 96, 99 -> "رعدوبرق" to "⛈️"
        else -> "ملایم" to "🌤️"
    }

    private fun localeForCountry(cc: String): Triple<String, String, String> = when (cc.uppercase()) {
        "IR" -> Triple("fa", "IR", "IR:fa")
        "DE" -> Triple("de", "DE", "DE:de")
        "FR" -> Triple("fr", "FR", "FR:fr")
        "NL" -> Triple("nl", "NL", "NL:nl")
        "TR" -> Triple("tr", "TR", "TR:tr")
        "AE" -> Triple("en-AE", "AE", "AE:en")
        "GB", "UK" -> Triple("en-GB", "GB", "GB:en")
        "US" -> Triple("en-US", "US", "US:en")
        "CA" -> Triple("en-CA", "CA", "CA:en")
        "SE" -> Triple("sv", "SE", "SE:sv")
        "FI" -> Triple("fi", "FI", "FI:fi")
        "JP" -> Triple("ja", "JP", "JP:ja")
        "SG" -> Triple("en-SG", "SG", "SG:en")
        "CH" -> Triple("de", "CH", "CH:de")
        else -> Triple("en-GB", cc.uppercase().ifBlank { "GB" }, "${cc.uppercase().ifBlank { "GB" }}:en")
    }

    fun refreshAsync(context: Context, isRunning: Boolean, key: String, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && key == lastRefreshKey && now - lastRefreshAt < 180_000L && _state.value.updatedAt > 0L) {
            return
        }
        lastRefreshKey = key
        lastRefreshAt = now
        val appCtx = context.applicationContext
        scope.launch { fetch(appCtx, isRunning, force) }
    }

    private suspend fun fetch(context: Context, isRunning: Boolean, force: Boolean) = withContext(Dispatchers.IO) {
        if (_state.value.loading && !force) return@withContext
        _state.value = _state.value.copy(loading = true, error = "")

        val proxyPort = if (isRunning) com.mlmvpn.scanner.MyVpnService.runtimeSocksPort else 0
        val clients = if (proxyPort > 0) listOf(buildClient(proxyPort), buildClient(0)) else listOf(buildClient(0))

        var city = ""
        var country = ""
        var cc = ""
        var lat: Double? = null
        var lon: Double? = null

        for (client in clients) {
            val geo = runCatching {
                val req = Request.Builder().url("https://ipwho.is/").header("User-Agent", "Parseh/4.1.1").get().build()
                client.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) return@use null
                    val j = JSONObject(r.body?.string().orEmpty())
                    if (j.has("success") && !j.optBoolean("success", true)) return@use null
                    j
                }
            }.getOrNull() ?: runCatching {
                val req = Request.Builder().url("https://ipapi.co/json/").header("User-Agent", "Parseh/4.1.1").get().build()
                client.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) return@use null
                    JSONObject(r.body?.string().orEmpty())
                }
            }.getOrNull()

            if (geo != null) {
                country = geo.optString("country").ifBlank { geo.optString("country_name") }
                cc = geo.optString("country_code").ifBlank { geo.optString("countryCode") }
                city = geo.optString("city").ifBlank { country }
                val la = geo.optDouble("latitude", Double.NaN)
                val lo = geo.optDouble("longitude", Double.NaN)
                if (!la.isNaN() && !lo.isNaN()) {
                    lat = la
                    lon = lo
                }
                if (cc.isNotBlank()) break
            }
        }

        if (cc.isBlank()) {
            _state.value = _state.value.copy(
                loading = false,
                conditionFa = "موقعیت در دسترس نیست",
                error = "network",
            )
            return@withContext
        }

        var tempC: Int? = null
        var condFa = "پایدار"
        var condIcon = "🌤️"
        var windKmh: Int? = null

        if (lat != null && lon != null) {
            val weatherUrl =
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code,wind_speed_10m"
            for (client in clients) {
                val w = runCatching {
                    val req = Request.Builder().url(weatherUrl).header("User-Agent", "Parseh/4.1.1").get().build()
                    client.newCall(req).execute().use { r ->
                        if (!r.isSuccessful) return@use null
                        JSONObject(r.body?.string().orEmpty()).optJSONObject("current")
                    }
                }.getOrNull()
                if (w != null) {
                    tempC = w.optDouble("temperature_2m").takeIf { !it.isNaN() }?.roundToInt()
                    val pair = wmoToFaAndIcon(w.optInt("weather_code", -1))
                    condFa = pair.first
                    condIcon = pair.second
                    windKmh = w.optDouble("wind_speed_10m").takeIf { !it.isNaN() }?.roundToInt()
                    break
                }
            }
        }

        val (hl, gl, ceid) = localeForCountry(cc)
        val newsUrl = "https://news.google.com/rss?hl=$hl&gl=$gl&ceid=$ceid"
        var headlines: List<NewsItem> = emptyList()
        for (client in clients) {
            val parsed = runCatching {
                val req = Request.Builder().url(newsUrl).header("User-Agent", "Parseh/4.1.1").get().build()
                client.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) return@use emptyList()
                    parseRss(r.body?.string().orEmpty(), maxItems = 5)
                }
            }.getOrDefault(emptyList())
            if (parsed.isNotEmpty()) {
                headlines = parsed
                break
            }
        }

        _state.value = RegionSnapshot(
            loading = false,
            city = city.ifBlank { country },
            country = country.ifBlank { cc },
            countryCode = cc.uppercase(),
            flag = flagFromCountryCode(cc),
            tempC = tempC,
            conditionFa = condFa,
            conditionIcon = condIcon,
            windKmh = windKmh,
            headlines = headlines,
            viaVpn = isRunning,
            updatedAt = System.currentTimeMillis(),
            error = "",
        )
    }

    private fun parseRss(xml: String, maxItems: Int): List<NewsItem> {
        if (xml.isBlank()) return emptyList()
        val items = mutableListOf<NewsItem>()
        val parser = Xml.newPullParser()
        parser.setInput(StringReader(xml))
        var inItem = false
        var tag = ""
        var title = ""
        var link = ""
        var source = ""

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT && items.size < maxItems) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    tag = parser.name
                    if (tag == "item") {
                        inItem = true
                        title = ""
                        link = ""
                        source = ""
                    }
                }
                XmlPullParser.TEXT -> if (inItem) {
                    val t = parser.text.orEmpty()
                    when (tag) {
                        "title" -> title += t
                        "link" -> link += t
                        "source" -> source += t
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "item" && inItem) {
                        val cleanTitle = title.trim().substringBeforeLast(" - ").trim()
                        if (cleanTitle.isNotBlank()) {
                            items.add(
                                NewsItem(
                                    title = cleanTitle,
                                    source = source.trim().ifBlank { title.trim().substringAfterLast(" - ", "").trim() },
                                    link = link.trim(),
                                )
                            )
                        }
                        inItem = false
                    }
                    tag = ""
                }
            }
            event = parser.next()
        }
        return items
    }
}
