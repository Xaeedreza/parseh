package com.mlmvpn.scanner.ui.home

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.preference.PreferenceManager
import com.mlmvpn.scanner.R
import com.mlmvpn.scanner.engines.adaptive.AdaptiveIspTuner
import com.mlmvpn.scanner.engines.dns.SmartDnsManager
import com.mlmvpn.scanner.engines.sanction.DefaultSanctionShield
import com.mlmvpn.scanner.ui.theme.HarmonyIconOrb
import com.mlmvpn.scanner.ui.theme.HarmonyPalette
import com.mlmvpn.scanner.ui.theme.HarmonyPillButton
import com.mlmvpn.scanner.ui.theme.HarmonyServiceCard
import com.mlmvpn.scanner.ui.theme.HarmonyStatusBadge
import kotlinx.coroutines.launch

private const val PREF_HARMONY_DOCK = "parseh_harmony_dock_ids_v1"
private val DEFAULT_DOCK_IDS = listOf("parseh_matrix", "warp", "smart_dns", "multi_hop", "settings")

private data class HarmonyFolderSpec(
    val id: String,
    val titleFa: String,
    val subtitleFa: String,
    val accent: Color,
    val ids: List<String>,
)

private val HARMONY_FOLDERS = listOf(
    HarmonyFolderSpec(
        id = "core_discovery",
        titleFa = "کشف و اتصال هوشمند",
        subtitleFa = "ماتریس • مامی • مستقیم • سپر CF",
        accent = HarmonyPalette.Turquoise,
        ids = listOf("parseh_matrix", "mami", "direct_dpi", "cf_bypass", "argo", "quick", "scout", "mae", "flux"),
    ),
    HarmonyFolderSpec(
        id = "free_networks",
        titleFa = "شبکه‌های آزاد VPN",
        subtitleFa = "وارپ • تور • سایفون • گف • آمنزیا",
        accent = HarmonyPalette.HarmonyBlue,
        ids = listOf(
            "warp", "masque", "wireguard", "warp_on_warp",
            "psiphon", "tor", "geph", "lantern",
            "amnezia", "proton", "windscribe", "outline",
            "npv", "vpngate", "openvpn", "urnetwork", "fenix",
        ),
    ),
    HarmonyFolderSpec(
        id = "cloud_configs",
        titleFa = "کلودفلر و ساخت کانفیگ",
        subtitleFa = "Xray • اسکنر • ثبت‌نام • گیت‌هاب",
        accent = HarmonyPalette.SaffronGold,
        ids = listOf("nodes", "cloud", "scanner", "service_hub", "github", "configstudio", "freeconfig", "tgproxy", "sublink", "fixed_ip"),
    ),
    HarmonyFolderSpec(
        id = "system_tools",
        titleFa = "ابزار، DNS و سیستم",
        subtitleFa = "DNS • چندپل • گره • همگام‌سازی",
        accent = HarmonyPalette.Amethyst,
        ids = listOf("smart_dns", "multi_hop", "antisanction", "iran", "fronting", "emergency_2", "emergency_3", "mlmchat", "game", "sovereign_sync", "lan", "store", "widgetstudio", "usage", "tutorial", "settings"),
    ),
)

private fun protocolTagFor(id: String): String = when (id) {
    "parseh_matrix" -> "8-MIRROR • REALITY • HY2"
    "smart_dns" -> "IR • ANTI-SANCTION • DoH"
    "multi_hop" -> "2-HOP / 3-HOP CHAIN"
    "service_hub" -> "IN-APP SIGNUP & TOKENS"
    "direct_dpi" -> "DIRECT • BYEDPI • DNSTT"
    "mami" -> "MAMI • 6-MODE SEALED"
    "argo" -> "ARGO • RSA-OAEP v3"
    "cf_bypass" -> "CF EDGE • ZERO-VPN"
    "scout" -> "PARSEH RADAR"
    "quick" -> "FAST-POOL • 20K+"
    "warp" -> "WARP • STEALTH PORTS"
    "masque" -> "HTTP/3 • QUIC MASQUE"
    "wireguard" -> "WIREGUARD • AWG"
    "warp_on_warp" -> "DOUBLE-HOP WARP"
    "psiphon" -> "PSIPHON STANDALONE"
    "tor" -> "TOR • LYREBIRD PT"
    "geph" -> "GEPH 5 • BLINDED"
    "lantern" -> "LANTERN CORE"
    "urnetwork" -> "DECENTRALIZED P2P"
    "mae" -> "ADAPTIVE MULTI-EXIT"
    "flux" -> "SMART GEO-FLUX"
    "fenix" -> "MOZILLA • WIREGUARD"
    "amnezia" -> "AMNEZIAWG • JUNK"
    "proton" -> "PROTON • FREE WG"
    "windscribe" -> "WSNET • STEALTH"
    "outline" -> "SHADOWSOCKS • AEAD"
    "npv" -> "NPV TUNNEL • V2"
    "vpngate" -> "SOFTETHER • RESIDENTIAL"
    "openvpn" -> "OPENVPN 3 • MBEDTLS"
    "github" -> "GITHUB ACTIONS RELAY"
    "cloud" -> "WORKERS & PAGES"
    "nodes" -> "XRAY-CORE v26.11"
    "scanner" -> "CLEAN-IP CDN SCAN"
    "freeconfig" -> "AUTO AGGREGATOR"
    "configstudio" -> "PANEL & SUB BUILDER"
    "tgproxy" -> "MTPROTO • WEB PROXY"
    "antisanction" -> "SANCTION SPLIT-DNS"
    "iran" -> "SERVERLESS v59"
    "fronting" -> "DOMAIN FRONTING"
    "emergency_2" -> "GOOGLE APPS SCRIPT"
    "emergency_3" -> "SNI SPOOF FRONT"
    "mlmchat" -> "P2P ENCRYPTED CHAT"
    "game" -> "LOW-JITTER BOOST"
    "sovereign_sync" -> "AES-256 DEVICE SYNC"
    "store" -> "CORE & DATA HUB"
    "lan" -> "HOTSPOT & LAN SHARE"
    "fixed_ip" -> "DEDICATED EXIT IP"
    "sublink" -> "SUBSCRIPTION LINK"
    "widgetstudio" -> "DESKTOP WIDGETS"
    "settings" -> "SYSTEM & DISPLAY"
    else -> "PARSEH OS"
}

private fun loadDockIds(context: Context): List<String> {
    val raw = PreferenceManager.getDefaultSharedPreferences(context).getString(PREF_HARMONY_DOCK, null)
    val parsed = raw?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.distinct()?.take(5)
    return if (!parsed.isNullOrEmpty()) parsed else DEFAULT_DOCK_IDS
}

private fun saveDockIds(context: Context, ids: List<String>) {
    PreferenceManager.getDefaultSharedPreferences(context).edit()
        .putString(PREF_HARMONY_DOCK, ids.distinct().take(5).joinToString(","))
        .apply()
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "کپی شد: $text", Toast.LENGTH_SHORT).show()
}

/**
 * Authentic HarmonyOS 4 / HarmonyOS NEXT Operating-System Shell for Parseh v4.1.
 *
 * Features:
 * - Super-Device Hero Service Widget with live traffic & silent Adaptive ISP/WARP Tuner bar
 * - Live 2x1 Smart Service Snippet Cards (Smart DNS 1-tap toggle & Multi-Hop 2/3-Hop builder)
 * - Iconic Huawei 2x2 Large Smart Folders with direct-launch inner icons + frosted expanded folder sheet
 * - Authentic Long-Press Service Card & Quick Settings popover on EVERY tool/icon
 * - Pull-down / Button Super Control Center with live ISP endpoints & toggles
 * - Customizable 5-slot Floating Ceramic Bottom Dock (pin/unpin via long-press!)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ParsehCockpitView(
    isRunning: Boolean,
    showTraffic: Boolean,
    trafficDown: Float,
    trafficUp: Float,
    liveEngines: Set<String>,
    onOpen: (HomeApp) -> Unit,
    onOpenSearch: () -> Unit,
    onSwitchToClassicGrid: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        AdaptiveIspTuner.init(context)
        SmartDnsManager.init(context)
    }

    val tune by AdaptiveIspTuner.state.collectAsState()
    val dnsState by SmartDnsManager.state.collectAsState()

    val allAppsMap = remember {
        (HomeDestinations.DOCK + HomeDestinations.GRID_DEFAULT).associateBy { it.id }
    }
    val activeEngine = remember(liveEngines, allAppsMap) {
        liveEngines.firstOrNull()?.let { allAppsMap[it] }
    }

    var dockIds by remember { mutableStateOf(loadDockIds(context)) }
    var expandedFolder by remember { mutableStateOf<HarmonyFolderSpec?>(null) }
    var contextApp by remember { mutableStateOf<HomeApp?>(null) }
    var showControlCenter by remember { mutableStateOf(false) }

    fun openContext(app: HomeApp) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        contextApp = app
    }

    fun togglePinInDock(appId: String) {
        val next = if (appId in dockIds) {
            if (dockIds.size > 2) dockIds - appId else dockIds
        } else {
            (listOf(appId) + dockIds).take(5)
        }
        dockIds = next
        saveDockIds(context, next)
        Toast.makeText(
            context,
            if (appId in next) "به داک سریع پایین پین شد" else "از داک حذف شد",
            Toast.LENGTH_SHORT,
        ).show()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(HarmonyPalette.CanvasBrush),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ── 1. HarmonyOS Desktop Status Bar ──────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { showControlCenter = true },
                ) {
                    ParsehPortraitOrb(active = isRunning, modifier = Modifier.size(42.dp))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "پـرسـه",
                                color = HarmonyPalette.PearlText,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Spacer(Modifier.width(6.dp))
                            HarmonyStatusBadge("OS 4.1", HarmonyPalette.Turquoise)
                        }
                        Text(
                            text = if (tune.running) "در حال بررسی بی‌صدای شبکه..." else "${tune.ispNameFa} • نگه دارید برای تنظیم سریع",
                            color = HarmonyPalette.MutedText,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    HarmonyHeaderIconBtn(Icons.Default.Tune, HarmonyPalette.Turquoise, "کنترل‌سنتر") {
                        showControlCenter = true
                    }
                    HarmonyHeaderIconBtn(Icons.Default.Search, HarmonyPalette.PearlText, "جستجو") {
                        onOpenSearch()
                    }
                }
            }

            // ── 2. HarmonyOS Service Widgets + Large Smart Folders Desktop ───────────────
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Hero Super-Device Connection Service Card
                item(key = "hero_widget") {
                    HarmonyHeroWidget(
                        isRunning = isRunning,
                        activeApp = activeEngine,
                        showTraffic = showTraffic,
                        trafficDown = trafficDown,
                        trafficUp = trafficUp,
                        tune = tune,
                        onPrimaryTap = {
                            if (activeEngine != null) onOpen(activeEngine)
                            else allAppsMap[tune.recommendedEngineId]?.let(onOpen) ?: allAppsMap["parseh_matrix"]?.let(onOpen)
                        },
                        onScanIsp = { scope.launch { AdaptiveIspTuner.runSilentTune(context, force = true) } },
                        onOpenControlCenter = { showControlCenter = true },
                    )
                }

                // 2x1 Live Service Snippet Cards (Smart DNS + Multi-Hop)
                item(key = "service_snippets") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val activeDns = remember(dnsState.activePresetId, dnsState.customIp) {
                            SmartDnsManager.activeDns(context)
                        }
                        HarmonyServiceCard(
                            active = dnsState.enabled,
                            cornerRadius = 24.dp,
                            padding = 13.dp,
                            modifier = Modifier
                                .weight(1f)
                                .combinedClickable(
                                    onClick = { allAppsMap["smart_dns"]?.let(onOpen) },
                                    onLongClick = { allAppsMap["smart_dns"]?.let(::openContext) },
                                ),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                HarmonyIconOrb(Icons.Default.Dns, HarmonyPalette.HarmonyBlue, size = 34.dp, filled = dnsState.enabled)
                                Switch(
                                    checked = dnsState.enabled,
                                    onCheckedChange = { SmartDnsManager.setEnabled(context, it) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color(0xFF041219),
                                        checkedTrackColor = HarmonyPalette.Turquoise,
                                    ),
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("DNS هوشمند", color = HarmonyPalette.PearlText, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                            Text(
                                if (dnsState.enabled) activeDns.nameFa else "خاموش • لمس برای انتخاب",
                                color = if (dnsState.enabled) HarmonyPalette.Turquoise else HarmonyPalette.MutedText,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        HarmonyServiceCard(
                            active = "multi_hop" in liveEngines,
                            cornerRadius = 24.dp,
                            padding = 13.dp,
                            modifier = Modifier
                                .weight(1f)
                                .combinedClickable(
                                    onClick = { allAppsMap["multi_hop"]?.let(onOpen) },
                                    onLongClick = { allAppsMap["multi_hop"]?.let(::openContext) },
                                ),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                HarmonyIconOrb(Icons.Default.Layers, HarmonyPalette.Amethyst, size = 34.dp, filled = "multi_hop" in liveEngines)
                                HarmonyStatusBadge("۲/۳ پل", HarmonyPalette.SaffronGold)
                            }
                            Spacer(Modifier.height(14.dp))
                            Text("اتصال چندپل", color = HarmonyPalette.PearlText, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                            Text(
                                if ("multi_hop" in liveEngines) "زنجیره فعال است" else "ترکیب ۲ یا ۳ VPN همزمان",
                                color = if ("multi_hop" in liveEngines) HarmonyPalette.Turquoise else HarmonyPalette.MutedText,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Iconic Huawei HarmonyOS 2x2 LARGE SMART FOLDERS (direct-launch mini icons + expand!)
                val folderPairs = HARMONY_FOLDERS.chunked(2)
                items(folderPairs.size, key = { "folder_row_$it" }) { rowIdx ->
                    val pair = folderPairs[rowIdx]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEach { folder ->
                            HarmonyLargeFolderCard(
                                folder = folder,
                                allAppsMap = allAppsMap,
                                liveEngines = liveEngines,
                                onOpenApp = onOpen,
                                onLongPressApp = ::openContext,
                                onExpand = { expandedFolder = folder },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }

                // HarmonyOS Service Tip Footer / Horizontal Quick Chips
                item(key = "quick_strip") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HarmonyPillButton("مرکز ثبت‌نام‌ها", icon = Icons.Default.VpnKey, accent = HarmonyPalette.SaffronGold) {
                            allAppsMap["service_hub"]?.let(onOpen)
                        }
                        HarmonyPillButton("بهینه‌سازی بی‌صدا", icon = Icons.Default.NetworkCheck, accent = HarmonyPalette.Turquoise) {
                            showControlCenter = true
                        }
                        HarmonyPillButton("سپر کلودفلر", icon = Icons.Default.Shield, accent = HarmonyPalette.Emerald) {
                            allAppsMap["cf_bypass"]?.let(onOpen)
                        }
                        HarmonyPillButton("نمای کاشی کلاسیک", icon = Icons.Default.GridView, accent = HarmonyPalette.MutedText) {
                            onSwitchToClassicGrid()
                        }
                    }
                }
            }

            // ── 3. HarmonyOS Floating Ceramic Smart Dock ─────────────────────────────────
            HarmonySmartDock(
                dockApps = dockIds.mapNotNull { allAppsMap[it] },
                liveEngines = liveEngines,
                onOpenApp = onOpen,
                onLongPressApp = ::openContext,
            )
        }

        // ── Expanded Frosted Large Folder Overlay ────────────────────────────────────
        AnimatedVisibility(
            visible = expandedFolder != null,
            enter = fadeIn(tween(180)) + scaleIn(tween(200), initialScale = 0.90f),
            exit = fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.92f),
        ) {
            val folder = expandedFolder
            if (folder != null) {
                BackHandler { expandedFolder = null }
                HarmonyExpandedFolderOverlay(
                    folder = folder,
                    apps = folder.ids.mapNotNull { allAppsMap[it] },
                    liveEngines = liveEngines,
                    onOpenApp = { app ->
                        expandedFolder = null
                        onOpen(app)
                    },
                    onLongPressApp = { app -> openContext(app) },
                    onDismiss = { expandedFolder = null },
                )
            }
        }

        // ── HarmonyOS Super Control Center Sheet ─────────────────────────────────────
        AnimatedVisibility(
            visible = showControlCenter,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
        ) {
            BackHandler { showControlCenter = false }
            HarmonyControlCenterOverlay(
                tune = tune,
                dnsEnabled = dnsState.enabled,
                dnsName = remember(dnsState.activePresetId, dnsState.customIp) { SmartDnsManager.activeDns(context).nameFa },
                sanctionOn = DefaultSanctionShield.enabled,
                onToggleSanction = { DefaultSanctionShield.setEnabled(context, it) },
                onToggleDns = { SmartDnsManager.setEnabled(context, it) },
                onRescanIsp = { scope.launch { AdaptiveIspTuner.runSilentTune(context, force = true) } },
                onCopyEndpoint = { ep -> copyToClipboard(context, "Parseh Endpoint", ep) },
                onOpenTile = { id ->
                    showControlCenter = false
                    allAppsMap[id]?.let(onOpen)
                },
                onClassicGrid = {
                    showControlCenter = false
                    onSwitchToClassicGrid()
                },
                onDismiss = { showControlCenter = false },
            )
        }

        // ── Authentic HarmonyOS Long-Press Service Card & Quick Settings Popover ─────
        AnimatedVisibility(
            visible = contextApp != null,
            enter = fadeIn(tween(160)) + scaleIn(tween(180), initialScale = 0.88f),
            exit = fadeOut(tween(130)) + scaleOut(tween(130), targetScale = 0.90f),
        ) {
            val app = contextApp
            if (app != null) {
                BackHandler { contextApp = null }
                HarmonyLongPressServiceCard(
                    app = app,
                    isLive = app.id in liveEngines,
                    isPinned = app.id in dockIds,
                    tune = tune,
                    onOpen = {
                        contextApp = null
                        onOpen(app)
                    },
                    onTogglePin = { togglePinInDock(app.id) },
                    onOpenMultiHop = {
                        contextApp = null
                        allAppsMap["multi_hop"]?.let(onOpen)
                    },
                    onOpenSmartDns = {
                        contextApp = null
                        allAppsMap["smart_dns"]?.let(onOpen)
                    },
                    onOpenServiceHub = {
                        contextApp = null
                        allAppsMap["service_hub"]?.let(onOpen)
                    },
                    onOpenWidgets = {
                        contextApp = null
                        allAppsMap["widgetstudio"]?.let(onOpen)
                    },
                    onSilentOptimize = {
                        scope.launch {
                            val res = AdaptiveIspTuner.runSilentTune(context, force = true)
                            Toast.makeText(
                                context,
                                if (res.bestWarpEndpoint.isNotBlank()) "بهترین اندپوینت پیدا شد: ${res.bestWarpEndpoint}"
                                else res.recommendedTipFa,
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    onCopyBestEndpoint = {
                        if (tune.bestWarpEndpoint.isNotBlank()) copyToClipboard(context, "WARP Endpoint", tune.bestWarpEndpoint)
                        else if (tune.bestCfIp.isNotBlank()) copyToClipboard(context, "CF Clean IP", tune.bestCfIp)
                    },
                    onDismiss = { contextApp = null },
                )
            }
        }
    }
}

@Composable
private fun HarmonyHeaderIconBtn(icon: ImageVector, tint: Color, desc: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(Color.White.copy(alpha = 0.09f))
            .border(0.8.dp, HarmonyPalette.CardBorderLit, RoundedCornerShape(13.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = desc, tint = tint, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun ParsehPortraitOrb(active: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .border(
                width = 1.5.dp,
                color = if (active) HarmonyPalette.Turquoise else HarmonyPalette.SaffronGold.copy(alpha = 0.78f),
                shape = RoundedCornerShape(14.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_parseh_portrait),
            contentDescription = "Parseh",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun HarmonyHeroWidget(
    isRunning: Boolean,
    activeApp: HomeApp?,
    showTraffic: Boolean,
    trafficDown: Float,
    trafficUp: Float,
    tune: AdaptiveIspTuner.TuneState,
    onPrimaryTap: () -> Unit,
    onScanIsp: () -> Unit,
    onOpenControlCenter: () -> Unit,
) {
    val inf = rememberInfiniteTransition(label = "harmony_pulse")
    val pulse by inf.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulse",
    )

    HarmonyServiceCard(active = isRunning, cornerRadius = 28.dp, padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clickable { onPrimaryTap() },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val r = size.minDimension / 2f
                    drawCircle(
                        color = (if (isRunning) HarmonyPalette.Turquoise else HarmonyPalette.SaffronGold).copy(alpha = 0.16f),
                        radius = r * (if (isRunning) pulse else 0.94f),
                        center = c,
                    )
                    drawCircle(
                        color = if (isRunning) HarmonyPalette.Turquoise else HarmonyPalette.SaffronGold.copy(alpha = 0.78f),
                        radius = r * 0.76f,
                        center = c,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
                Icon(
                    imageVector = if (isRunning) Icons.Default.Shield else Icons.Default.RocketLaunch,
                    contentDescription = null,
                    tint = if (isRunning) HarmonyPalette.Turquoise else HarmonyPalette.SaffronGold,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f).clickable { onPrimaryTap() }) {
                Text(
                    text = if (isRunning) "متصل • ${activeApp?.let { stringResource(it.labelRes) } ?: "تونل پرسه"}"
                    else "پرسه OS • آمادهٔ اتصال هوشمند",
                    color = HarmonyPalette.PearlText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                if (showTraffic || isRunning) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Download, contentDescription = null, tint = HarmonyPalette.Turquoise, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(String.format("%.1f MB", trafficDown), color = HarmonyPalette.Turquoise, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        Spacer(Modifier.width(12.dp))
                        Icon(Icons.Default.Upload, contentDescription = null, tint = HarmonyPalette.SaffronGold, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(String.format("%.1f MB", trafficUp), color = HarmonyPalette.SaffronGold, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                } else {
                    Text(
                        "لمس طولانی روی هر ابزار = منوی تنظیمات سریع HarmonyOS",
                        color = HarmonyPalette.MutedText,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Subtle Silent Adaptive ISP / WARP Endpoint Strip (specifically built for strict ISPs like TCI / مخابرات)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White.copy(alpha = 0.07f))
                .border(0.7.dp, Color.White.copy(alpha = 0.11f), RoundedCornerShape(16.dp))
                .clickable { onOpenControlCenter() }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.NetworkCheck,
                contentDescription = null,
                tint = if (tune.strictness == AdaptiveIspTuner.Strictness.HIGH) HarmonyPalette.SaffronGold else HarmonyPalette.Turquoise,
                modifier = Modifier.size(17.dp),
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (tune.bestWarpEndpoint.isNotBlank())
                        "${tune.ispNameFa} • WARP: ${tune.bestWarpEndpoint} (${tune.bestWarpMs}ms)"
                    else tune.ispNameFa,
                    color = HarmonyPalette.PearlText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = tune.recommendedTipFa,
                    color = HarmonyPalette.MutedText,
                    fontSize = 9.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(HarmonyPalette.Turquoise.copy(alpha = 0.16f))
                    .clickable { onScanIsp() },
                contentAlignment = Alignment.Center,
            ) {
                if (tune.running) {
                    CircularProgressIndicator(modifier = Modifier.size(13.dp), color = HarmonyPalette.Turquoise, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = "پایش مجدد", tint = HarmonyPalette.Turquoise, modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HarmonyLargeFolderCard(
    folder: HarmonyFolderSpec,
    allAppsMap: Map<String, HomeApp>,
    liveEngines: Set<String>,
    onOpenApp: (HomeApp) -> Unit,
    onLongPressApp: (HomeApp) -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val apps = remember(folder.ids, allAppsMap) { folder.ids.mapNotNull { allAppsMap[it] } }
    val directApps = apps.take(5)
    val remaining = (apps.size - 5).coerceAtLeast(0)
    val hasActive = apps.any { it.id in liveEngines }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF1D2D48).copy(alpha = 0.72f),
                        Color(0xFF101B2E).copy(alpha = 0.84f),
                    )
                )
            )
            .border(
                width = if (hasActive) 1.3.dp else 0.9.dp,
                brush = Brush.linearGradient(
                    listOf(
                        if (hasActive) HarmonyPalette.Turquoise.copy(alpha = 0.85f) else folder.accent.copy(alpha = 0.42f),
                        Color.White.copy(alpha = 0.08f),
                    )
                ),
                shape = RoundedCornerShape(26.dp),
            )
            .padding(11.dp),
    ) {
        // Row 1: 3 Direct-launch mini icons (Huawei Large Folder style!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            for (i in 0 until 3) {
                val app = directApps.getOrNull(i)
                if (app != null) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .combinedClickable(
                                onClick = { onOpenApp(app) },
                                onLongClick = { onLongPressApp(app) },
                            )
                            .padding(vertical = 3.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppIconTile(app = app, size = 40.dp, connected = app.id in liveEngines)
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        // Row 2: 2 Direct-launch icons + Expand "+N" pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (i in 3 until 5) {
                val app = directApps.getOrNull(i)
                if (app != null) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .combinedClickable(
                                onClick = { onOpenApp(app) },
                                onLongClick = { onLongPressApp(app) },
                            )
                            .padding(vertical = 3.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppIconTile(app = app, size = 40.dp, connected = app.id in liveEngines)
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp)
                    .height(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(folder.accent.copy(alpha = 0.18f))
                    .border(0.7.dp, folder.accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .clickable { onExpand() },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (remaining > 0) "+$remaining" else "همه",
                    color = folder.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { onExpand() }
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = folder.titleFa,
                color = HarmonyPalette.PearlText,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = folder.subtitleFa,
                color = HarmonyPalette.DimText,
                fontSize = 9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HarmonyExpandedFolderOverlay(
    folder: HarmonyFolderSpec,
    apps: List<HomeApp>,
    liveEngines: Set<String>,
    onOpenApp: (HomeApp) -> Unit,
    onLongPressApp: (HomeApp) -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF040A14).copy(alpha = 0.84f))
            .clickable { onDismiss() }
            .padding(horizontal = 18.dp, vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(30.dp))
                .background(HarmonyPalette.CardSurfaceBrush)
                .border(1.dp, folder.accent.copy(alpha = 0.48f), RoundedCornerShape(30.dp))
                .clickable(enabled = false) {}
                .padding(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(folder.titleFa, color = HarmonyPalette.PearlText, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    Text("لمس طولانی روی هر ابزار برای منوی تنظیمات سریع", color = HarmonyPalette.MutedText, fontSize = 11.sp)
                }
                HarmonyHeaderIconBtn(Icons.Default.Close, HarmonyPalette.PearlText, "بستن", onDismiss)
            }
            Spacer(Modifier.height(14.dp))
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(390.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val rows = apps.chunked(3)
                items(rows.size) { rIdx ->
                    val rowApps = rows[rIdx]
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowApps.forEach { app ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color.White.copy(alpha = 0.06f))
                                    .combinedClickable(
                                        onClick = { onOpenApp(app) },
                                        onLongClick = { onLongPressApp(app) },
                                    )
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                AppIconTile(app = app, size = 48.dp, connected = app.id in liveEngines)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = stringResource(app.labelRes),
                                    color = HarmonyPalette.PearlText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    textAlign = TextAlign.Center,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        repeat(3 - rowApps.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun HarmonyControlCenterOverlay(
    tune: AdaptiveIspTuner.TuneState,
    dnsEnabled: Boolean,
    dnsName: String,
    sanctionOn: Boolean,
    onToggleSanction: (Boolean) -> Unit,
    onToggleDns: (Boolean) -> Unit,
    onRescanIsp: () -> Unit,
    onCopyEndpoint: (String) -> Unit,
    onOpenTile: (String) -> Unit,
    onClassicGrid: () -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF040A14).copy(alpha = 0.88f))
            .clickable { onDismiss() }
            .padding(horizontal = 16.dp, vertical = 28.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(30.dp))
                .background(HarmonyPalette.CanvasBrush)
                .border(1.dp, HarmonyPalette.Turquoise.copy(alpha = 0.42f), RoundedCornerShape(30.dp))
                .clickable(enabled = false) {}
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("کنترل‌سنتر پرسه OS", color = HarmonyPalette.PearlText, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                    Text("مدیریت یکپارچهٔ ضدتحریم، DNS و بهینه‌سازی بی‌صدای شبکه", color = HarmonyPalette.MutedText, fontSize = 11.sp)
                }
                HarmonyHeaderIconBtn(Icons.Default.Close, HarmonyPalette.PearlText, "بستن", onDismiss)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HarmonyServiceCard(active = sanctionOn, cornerRadius = 22.dp, padding = 12.dp, modifier = Modifier.weight(1f), onClick = { onToggleSanction(!sanctionOn) }) {
                    Icon(Icons.Default.Security, null, tint = if (sanctionOn) HarmonyPalette.Turquoise else HarmonyPalette.MutedText, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.height(6.dp))
                    Text("سپر ضدتحریم", color = HarmonyPalette.PearlText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(if (sanctionOn) "فعال پیش‌فرض" else "خاموش", color = if (sanctionOn) HarmonyPalette.Turquoise else HarmonyPalette.DimText, fontSize = 10.sp)
                }
                HarmonyServiceCard(active = dnsEnabled, cornerRadius = 22.dp, padding = 12.dp, modifier = Modifier.weight(1f), onClick = { onToggleDns(!dnsEnabled) }) {
                    Icon(Icons.Default.Dns, null, tint = if (dnsEnabled) HarmonyPalette.Turquoise else HarmonyPalette.MutedText, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.height(6.dp))
                    Text("DNS هوشمند", color = HarmonyPalette.PearlText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(if (dnsEnabled) dnsName else "خاموش", color = if (dnsEnabled) HarmonyPalette.Turquoise else HarmonyPalette.DimText, fontSize = 10.sp, maxLines = 1)
                }
            }

            // Silent Adaptive ISP & WARP Endpoints Panel
            HarmonyServiceCard(active = tune.strictness == AdaptiveIspTuner.Strictness.HIGH, cornerRadius = 22.dp, padding = 14.dp) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("بهینه‌ساز بی‌صدای اپراتور (${tune.ispNameFa})", color = HarmonyPalette.PearlText, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        Text(tune.strictness.labelFa, color = HarmonyPalette.SaffronGold, fontSize = 10.sp)
                    }
                    HarmonyPillButton(if (tune.running) "در حال اسکن..." else "اسکن مجدد", icon = Icons.Default.Refresh, accent = HarmonyPalette.Turquoise, onClick = onRescanIsp)
                }
                Spacer(Modifier.height(6.dp))
                Text(tune.recommendedTipFa, color = HarmonyPalette.MutedText, fontSize = 11.sp, lineHeight = 16.sp)
                if (tune.workingEndpoints.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    tune.workingEndpoints.take(4).forEach { ep ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.06f))
                                .clickable { onCopyEndpoint(ep.address) }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                HarmonyStatusBadge(ep.kind, if (ep.kind == "WARP") HarmonyPalette.SaffronGold else HarmonyPalette.Turquoise)
                                Text(ep.address, color = HarmonyPalette.PearlText, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${ep.latencyMs} ms", color = HarmonyPalette.Emerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Icon(Icons.Default.ContentCopy, null, tint = HarmonyPalette.MutedText, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HarmonyPillButton("مرکز ثبت‌نام", icon = Icons.Default.VpnKey, accent = HarmonyPalette.SaffronGold, modifier = Modifier.weight(1f)) { onOpenTile("service_hub") }
                HarmonyPillButton("تنظیمات", icon = Icons.Default.Tune, accent = HarmonyPalette.Turquoise, modifier = Modifier.weight(1f)) { onOpenTile("settings") }
            }
            HarmonyPillButton("تغییر به نمای کاشی کلاسیک", icon = Icons.Default.GridView, accent = HarmonyPalette.MutedText, modifier = Modifier.fillMaxWidth(), onClick = onClassicGrid)
        }
    }
}

@Composable
private fun HarmonyLongPressServiceCard(
    app: HomeApp,
    isLive: Boolean,
    isPinned: Boolean,
    tune: AdaptiveIspTuner.TuneState,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit,
    onOpenMultiHop: () -> Unit,
    onOpenSmartDns: () -> Unit,
    onOpenServiceHub: () -> Unit,
    onOpenWidgets: () -> Unit,
    onSilentOptimize: () -> Unit,
    onCopyBestEndpoint: () -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF040A14).copy(alpha = 0.78f))
            .clickable { onDismiss() }
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(HarmonyPalette.CardSurfaceBrush)
                .border(1.1.dp, HarmonyPalette.Turquoise.copy(alpha = 0.55f), RoundedCornerShape(28.dp))
                .clickable(enabled = false) {}
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIconTile(app = app, size = 50.dp, connected = isLive)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(app.labelRes), color = HarmonyPalette.PearlText, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                    Text(protocolTagFor(app.id), color = HarmonyPalette.SaffronGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                HarmonyStatusBadge(if (isLive) "متصل" else "آماده", if (isLive) HarmonyPalette.Emerald else HarmonyPalette.Turquoise)
            }

            Box(Modifier.fillMaxWidth().height(0.8.dp).background(Color.White.copy(alpha = 0.12f)))

            ContextActionRow(Icons.Default.OpenInNew, "باز کردن ابزار", HarmonyPalette.Turquoise, onOpen)
            ContextActionRow(
                Icons.Default.NetworkCheck,
                if (tune.bestWarpEndpoint.isNotBlank()) "بهینه‌سازی بی‌صدا (${tune.bestWarpEndpoint})" else "بهینه‌سازی بی‌صدا برای اینترنت فعلی",
                HarmonyPalette.SaffronGold,
                onSilentOptimize,
            )
            if (tune.bestWarpEndpoint.isNotBlank() || tune.bestCfIp.isNotBlank()) {
                ContextActionRow(Icons.Default.ContentCopy, "کپی سریع‌ترین آی‌پی/پورت سالم", HarmonyPalette.Emerald, onCopyBestEndpoint)
            }
            ContextActionRow(Icons.Default.PushPin, if (isPinned) "حذف از داک پایین" else "پین در داک سریع پایین", HarmonyPalette.HarmonyBlue, onTogglePin)
            ContextActionRow(Icons.Default.Layers, "ترکیب در زنجیرهٔ ۲پل / ۳پل", HarmonyPalette.Amethyst, onOpenMultiHop)
            ContextActionRow(Icons.Default.Dns, "جفت‌سازی با DNS هوشمند", HarmonyPalette.Turquoise, onOpenSmartDns)
            ContextActionRow(Icons.Default.VpnKey, "ثبت‌نام / دریافت توکن سرویس‌ها", HarmonyPalette.SaffronGold, onOpenServiceHub)
            ContextActionRow(Icons.Default.Widgets, "ساخت ویجت دسکتاپ گوشی", HarmonyPalette.RoseCoral, onOpenWidgets)
        }
    }
}

@Composable
private fun ContextActionRow(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .clickable { onClick() }
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, color = HarmonyPalette.PearlText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HarmonySmartDock(
    dockApps: List<HomeApp>,
    liveEngines: Set<String>,
    onOpenApp: (HomeApp) -> Unit,
    onLongPressApp: (HomeApp) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF0C1524).copy(alpha = 0.92f))
                .border(
                    width = 1.dp,
                    brush = Brush.horizontalGradient(
                        listOf(HarmonyPalette.Turquoise.copy(alpha = 0.45f), HarmonyPalette.SaffronGold.copy(alpha = 0.35f))
                    ),
                    shape = RoundedCornerShape(28.dp),
                )
                .padding(horizontal = 10.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            dockApps.forEach { app ->
                val isLive = app.id in liveEngines
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .combinedClickable(
                            onClick = { onOpenApp(app) },
                            onLongClick = { onLongPressApp(app) },
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AppIconTile(app = app, size = 44.dp, connected = isLive)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(app.labelRes),
                        color = if (isLive) HarmonyPalette.Turquoise else HarmonyPalette.MutedText,
                        fontSize = 9.5.sp,
                        fontWeight = if (isLive) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
