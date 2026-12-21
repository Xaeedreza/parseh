package com.mlmvpn.scanner.ui.mami

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mlmvpn.scanner.MyVpnService
import com.mlmvpn.scanner.data.ScanGuard
import com.mlmvpn.scanner.engines.mami.MamiEngine
import com.mlmvpn.scanner.ui.LocalSystemBottomPadding
import com.mlmvpn.scanner.ui.LocalSystemTopPadding
import com.mlmvpn.scanner.ui.multihop.MultiHopQuickBar
import com.mlmvpn.scanner.ui.theme.HarmonyPalette
import com.mlmvpn.scanner.ui.theme.HarmonyServiceCard
import com.mlmvpn.scanner.ui.theme.HarmonyStatusBadge
import com.mlmvpn.scanner.utils.LocalPort
import com.mlmvpn.scanner.utils.NetworkSettings
import com.mlmvpn.scanner.utils.SafeStart
import kotlinx.coroutines.launch

@Composable
fun MamiScreen(
    onBack: () -> Unit,
    onOpenMultiHop: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val st by MamiEngine.state.collectAsState()

    LaunchedEffect(Unit) {
        MamiEngine.init(context)
        MamiEngine.loadServers(context)
    }

    val vpnPhase by MyVpnService.connectionPhaseFlow.collectAsState()
    val vpnNode by MyVpnService.connectedNodeIdFlow.collectAsState()
    val isOurs = vpnNode == MamiEngine.NODE_ID
    val isActive = isOurs && vpnPhase == MyVpnService.Phase.CONNECTED
    val isConnecting = st.busy || (isOurs && vpnPhase == MyVpnService.Phase.CONNECTING)

    var pendingUri by remember { mutableStateOf<String?>(null) }

    fun startVpn(uri: String) {
        val intent = Intent(context, MyVpnService::class.java).apply {
            putExtra("NODE_URI", uri)
            putExtra("NODE_ID", MamiEngine.NODE_ID)
            putExtra("MTU_PROFILE", NetworkSettings.Method.V2RAY.id)
            putExtra("PROXY_MODE", NetworkSettings.proxyMode(context))
            putExtra("LOCAL_PORT", LocalPort.getString(context))
        }
        SafeStart.service(context, intent)
    }

    val vpnPrepare = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            pendingUri?.let { startVpn(it) }
        }
        pendingUri = null
    }

    fun connectUri(uri: String) {
        ScanGuard.run(ScanGuard.Reason.CONNECT_VPN) {
            val prep = try { VpnService.prepare(context) } catch (_: Exception) { null }
            if (prep != null) {
                pendingUri = uri
                vpnPrepare.launch(prep)
            } else {
                startVpn(uri)
            }
        }
    }

    fun toggleConnect() {
        if (isActive || (isOurs && vpnPhase == MyVpnService.Phase.CONNECTING)) {
            SafeStart.service(context, Intent(context, MyVpnService::class.java).apply { action = "STOP" })
            return
        }
        scope.launch {
            val uri = MamiEngine.buildConnectUri(context)
            if (uri == null) {
                Toast.makeText(context, "پاسخی از سرورهای این روش دریافت نشد؛ بروزرسانی بزنید", Toast.LENGTH_LONG).show()
            } else {
                connectUri(uri)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyPalette.CanvasBrush)
            .padding(top = LocalSystemTopPadding.current, bottom = LocalSystemBottomPadding.current),
    ) {
        // HarmonyOS Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.09f))
                    .clickable { onBack() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = "بازگشت", tint = HarmonyPalette.PearlText, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("مامی (۶ روش هوشمند)", color = HarmonyPalette.PearlText, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Text("لیست زندهٔ سرورها + اتصال خودکار و اختصاصی", color = HarmonyPalette.MutedText, fontSize = 11.sp)
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(HarmonyPalette.Turquoise.copy(alpha = 0.16f))
                    .clickable(enabled = !st.serversLoading) {
                        scope.launch { MamiEngine.loadServers(context) }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (st.serversLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = HarmonyPalette.Turquoise, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = "بروزرسانی لیست", tint = HarmonyPalette.Turquoise, modifier = Modifier.size(20.dp))
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                HarmonyServiceCard(active = isActive, onClick = { if (!st.busy) toggleConnect() }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (isActive) HarmonyPalette.Turquoise.copy(alpha = 0.22f) else HarmonyPalette.SaffronGold.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isConnecting) {
                                CircularProgressIndicator(modifier = Modifier.size(26.dp), color = HarmonyPalette.Turquoise, strokeWidth = 2.5.dp)
                            } else {
                                Icon(Icons.Default.PowerSettingsNew, contentDescription = null, tint = if (isActive) HarmonyPalette.Turquoise else HarmonyPalette.SaffronGold, modifier = Modifier.size(28.dp))
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    isActive -> "مامی پرسه متصل است (${st.selectedMethod.titleFa})"
                                    isConnecting -> "در حال برقراری نشست مامی..."
                                    else -> "اتصال به سریع‌ترین سرور مامی"
                                },
                                color = HarmonyPalette.PearlText,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(st.stepMessage, color = HarmonyPalette.MutedText, fontSize = 11.sp, lineHeight = 17.sp)
                        }
                    }
                }
            }

            item {
                MultiHopQuickBar(onOpenMultiHop = onOpenMultiHop, modifier = Modifier.padding(horizontal = 0.dp))
            }

            // 6 Method Selector Card
            item {
                Text("انتخاب روش اتصال مامی", color = HarmonyPalette.PearlText, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 4.dp))
                Spacer(Modifier.height(6.dp))
                HarmonyServiceCard(padding = 8.dp) {
                    MamiEngine.Method.entries.forEachIndexed { idx, m ->
                        val sel = st.selectedMethod == m
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (sel) HarmonyPalette.Turquoise.copy(alpha = 0.12f) else Color.Transparent)
                                .clickable {
                                    MamiEngine.selectMethod(context, m)
                                    scope.launch { MamiEngine.loadServers(context, m) }
                                }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = if (sel) HarmonyPalette.Turquoise else HarmonyPalette.SaffronGold, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(m.titleFa, color = HarmonyPalette.PearlText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.width(8.dp))
                                    HarmonyStatusBadge(m.badge, if (sel) HarmonyPalette.Turquoise else HarmonyPalette.SaffronGold)
                                }
                                Text(m.descFa, color = HarmonyPalette.MutedText, fontSize = 10.sp)
                            }
                            RadioButton(
                                selected = sel,
                                onClick = {
                                    MamiEngine.selectMethod(context, m)
                                    scope.launch { MamiEngine.loadServers(context, m) }
                                },
                                colors = RadioButtonDefaults.colors(selectedColor = HarmonyPalette.Turquoise),
                            )
                        }
                        if (idx < MamiEngine.Method.entries.lastIndex) {
                            Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(0.5.dp).background(Color.White.copy(alpha = 0.08f)))
                        }
                    }
                }
            }

            // Live Selectable Server List (RESTORED for AUTO & all 6 methods!)
            item {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "لیست سرورهای آمادهٔ «${st.selectedMethod.titleFa}» (${st.servers.size})",
                        color = HarmonyPalette.PearlText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    if (st.serversLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), color = HarmonyPalette.Turquoise, strokeWidth = 2.dp)
                    }
                }
            }

            if (st.servers.isEmpty()) {
                item {
                    HarmonyServiceCard {
                        Text(
                            text = if (st.serversLoading) "در حال دریافت و پینگ‌گیری سرورهای مامی..." else "سروری بارگذاری نشد. روی آیکون بروزرسانی بالا بزنید.",
                            color = HarmonyPalette.MutedText,
                            fontSize = 12.sp,
                        )
                    }
                }
            } else {
                items(st.servers, key = { it.id }) { srv ->
                    val alive = srv.latencyMs > 0
                    HarmonyServiceCard(
                        active = false,
                        cornerRadius = 18.dp,
                        padding = 12.dp,
                        onClick = { connectUri(srv.uri) },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Bolt,
                                contentDescription = null,
                                tint = if (alive) HarmonyPalette.Emerald else HarmonyPalette.SaffronGold,
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    HarmonyStatusBadge(srv.protocolBadge, HarmonyPalette.Turquoise)
                                    if (srv.fromSealed) {
                                        Spacer(Modifier.width(6.dp))
                                        HarmonyStatusBadge("رسمی مامی", HarmonyPalette.SaffronGold)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(srv.country, color = HarmonyPalette.MutedText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(srv.label, color = HarmonyPalette.PearlText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                text = if (alive) "${srv.latencyMs} ms" else "اتصال",
                                color = if (alive) HarmonyPalette.Emerald else HarmonyPalette.Turquoise,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}
