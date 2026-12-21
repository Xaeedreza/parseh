package com.mlmvpn.scanner.ui.parsehmatrix

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mlmvpn.scanner.MyVpnService
import com.mlmvpn.scanner.data.ScanGuard
import com.mlmvpn.scanner.engines.parsehmatrix.ParsehMatrixEngine
import com.mlmvpn.scanner.ui.LocalSystemBottomPadding
import com.mlmvpn.scanner.ui.LocalSystemTopPadding
import com.mlmvpn.scanner.ui.multihop.MultiHopQuickBar
import com.mlmvpn.scanner.ui.theme.HarmonyIconOrb
import com.mlmvpn.scanner.ui.theme.HarmonyPalette
import com.mlmvpn.scanner.ui.theme.HarmonyPillButton
import com.mlmvpn.scanner.ui.theme.HarmonyServiceCard
import com.mlmvpn.scanner.ui.theme.HarmonyStatusBadge
import com.mlmvpn.scanner.utils.LocalPort
import com.mlmvpn.scanner.utils.NetworkSettings
import com.mlmvpn.scanner.utils.SafeStart
import kotlinx.coroutines.launch

@Composable
fun ParsehMatrixScreen(
    onBack: () -> Unit,
    onOpenMultiHop: () -> Unit = {},
    onOpenVpnGate: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val st by ParsehMatrixEngine.state.collectAsState()

    LaunchedEffect(Unit) {
        ParsehMatrixEngine.init(context)
        if (st.nodes.isEmpty()) ParsehMatrixEngine.refreshFeeds(context)
    }

    val vpnPhase by MyVpnService.connectionPhaseFlow.collectAsState()
    val vpnNode by MyVpnService.connectedNodeIdFlow.collectAsState()
    val isOurs = vpnNode == ParsehMatrixEngine.NODE_ID
    val isActive = isOurs && vpnPhase == MyVpnService.Phase.CONNECTED
    val isBusy = st.loading || st.racing || (isOurs && vpnPhase == MyVpnService.Phase.CONNECTING)

    var pendingPayload by remember { mutableStateOf<String?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var newSourceName by remember { mutableStateOf("") }
    var newSourceUrl by remember { mutableStateOf("") }

    fun startVpn(payload: String) {
        val intent = Intent(context, MyVpnService::class.java).apply {
            putExtra("NODE_URI", payload)
            putExtra("NODE_ID", ParsehMatrixEngine.NODE_ID)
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
            pendingPayload?.let { startVpn(it) }
        }
        pendingPayload = null
    }

    fun connectNode(node: ParsehMatrixEngine.MatrixNode) {
        ScanGuard.run(ScanGuard.Reason.CONNECT_VPN) {
            val payload = ParsehMatrixEngine.buildNodePayloadForVpnService(context, node, LocalPort.get(context))
            val prep = try { VpnService.prepare(context) } catch (_: Exception) { null }
            if (prep != null) {
                pendingPayload = payload
                vpnPrepare.launch(prep)
            } else {
                startVpn(payload)
            }
        }
    }

    fun toggleSmartRace() {
        if (isActive) {
            SafeStart.service(context, Intent(context, MyVpnService::class.java).apply { action = "STOP" })
            return
        }
        scope.launch {
            val best = ParsehMatrixEngine.raceAndPickBest(context)
            if (best == null) {
                Toast.makeText(context, "سرور پاسخگویی در این فیلتر یافت نشد", Toast.LENGTH_LONG).show()
            } else {
                connectNode(best)
            }
        }
    }

    val visibleNodes = remember(st.nodes, st.filter, st.liveOnly) {
        st.nodes.filter {
            (st.filter == ParsehMatrixEngine.ProtoFilter.ALL || it.filterKind == st.filter) &&
                (!st.liveOnly || it.latencyMs > 0)
        }.take(60)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyPalette.CanvasBrush)
            .padding(top = LocalSystemTopPadding.current, bottom = LocalSystemBottomPadding.current),
    ) {
        // HarmonyOS Top Bar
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
                Text("کشف هوشمند و ماتریس آزاد پرسه", color = HarmonyPalette.PearlText, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Text("دریافت ضد‌فیلتر با ۸ لایه آینه و تست زنده (حتی بدون VPN)", color = HarmonyPalette.MutedText, fontSize = 11.sp)
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(HarmonyPalette.Turquoise.copy(alpha = 0.16f))
                    .border(0.8.dp, HarmonyPalette.Turquoise.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .clickable { showAddDialog = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Add, contentDescription = "افزودن منبع", tint = HarmonyPalette.Turquoise, modifier = Modifier.size(20.dp))
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Hero Discovery Radar Card
            item(key = "hero") {
                HarmonyServiceCard(active = isActive, onClick = { if (!st.racing && !st.loading) toggleSmartRace() }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (isActive) HarmonyPalette.Turquoise.copy(alpha = 0.24f) else HarmonyPalette.SaffronGold.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(26.dp), color = HarmonyPalette.Turquoise, strokeWidth = 2.6.dp)
                            } else {
                                Icon(
                                    Icons.Default.PowerSettingsNew,
                                    contentDescription = null,
                                    tint = if (isActive) HarmonyPalette.Turquoise else HarmonyPalette.SaffronGold,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = when {
                                        isActive -> "متصل به ماتریس آزاد پرسه"
                                        isBusy -> "در حال کشف و رادار زنده..."
                                        else -> "رادار هوشمند + اتصال سریع‌ترین"
                                    },
                                    color = HarmonyPalette.PearlText,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = st.statusText,
                                color = HarmonyPalette.MutedText,
                                fontSize = 11.sp,
                                lineHeight = 17.sp,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HarmonyPillButton(
                            label = if (st.loading) "در حال دریافت..." else "دریافت ضد‌فیلتر",
                            icon = Icons.Default.CloudSync,
                            selected = !st.loading && !st.racing,
                            accent = HarmonyPalette.Turquoise,
                            onClick = { scope.launch { ParsehMatrixEngine.refreshFeeds(context) } },
                            modifier = Modifier.weight(1f),
                        )
                        HarmonyPillButton(
                            label = if (st.racing) "در حال تست..." else "تست زنده سرورها",
                            icon = Icons.Default.Radar,
                            selected = false,
                            accent = HarmonyPalette.SaffronGold,
                            onClick = { scope.launch { ParsehMatrixEngine.raceAndPickBest(context) } },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // VPN Gate Anti-Filter Mirror Card
            item(key = "vpngate_bridge") {
                HarmonyServiceCard(cornerRadius = 20.dp, padding = 14.dp, onClick = onOpenVpnGate) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        HarmonyIconOrb(Icons.Default.Public, HarmonyPalette.HarmonyBlue, size = 38.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("سرورهای VPN Gate با آینه‌های ضد‌فیلتر", color = HarmonyPalette.PearlText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("عبور خودکار از فیلترینگ ایران با jsDelivr، Fastly و رله‌های پشتیبان", color = HarmonyPalette.MutedText, fontSize = 10.sp)
                        }
                        HarmonyStatusBadge("باز کردن", HarmonyPalette.Turquoise)
                    }
                }
            }

            // Multi-Hop Quick Bar
            item(key = "multihop") {
                MultiHopQuickBar(onOpenMultiHop = onOpenMultiHop, modifier = Modifier.padding(horizontal = 0.dp))
            }

            // Source Health Horizontal Telemetry Strip
            if (st.sourceHealth.isNotEmpty()) {
                item(key = "source_health") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "وضعیت منابع دریافتی (${st.sourceHealth.count { it.ok }}/${st.sourceHealth.size} سالم)",
                            color = HarmonyPalette.MutedText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            st.sourceHealth.forEach { sh ->
                                val col = if (sh.ok) HarmonyPalette.Emerald else HarmonyPalette.RoseCoral
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(col.copy(alpha = 0.13f))
                                        .border(0.7.dp, col.copy(alpha = 0.42f), RoundedCornerShape(14.dp))
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(sh.name, color = HarmonyPalette.PearlText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        if (sh.ok) "${sh.nodeCount} • ${sh.mirrorUsed}" else "قطع",
                                        color = col,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Custom User Sources Manager
            if (st.customSources.isNotEmpty()) {
                item(key = "custom_sources") {
                    HarmonyServiceCard(cornerRadius = 20.dp, padding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("منابع دلخواه من (${st.customSources.size})", color = HarmonyPalette.PearlText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            HarmonyPillButton(label = "افزودن", icon = Icons.Default.Add, accent = HarmonyPalette.Turquoise, onClick = { showAddDialog = true })
                        }
                        Spacer(Modifier.height(8.dp))
                        st.customSources.forEach { cs ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Switch(
                                    checked = cs.enabled,
                                    onCheckedChange = { ParsehMatrixEngine.toggleCustomSource(context, cs.id) },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF041219), checkedTrackColor = HarmonyPalette.Turquoise),
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(cs.name, color = HarmonyPalette.PearlText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    Text(cs.primaryUrl, color = HarmonyPalette.DimText, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { ParsehMatrixEngine.removeCustomSource(context, cs.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "حذف", tint = HarmonyPalette.RoseCoral, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Protocol Filters + Live Only Toggle
            item(key = "filters") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ParsehMatrixEngine.ProtoFilter.entries.forEach { pf ->
                            HarmonyPillButton(
                                label = pf.labelFa,
                                selected = st.filter == pf,
                                accent = HarmonyPalette.Turquoise,
                                onClick = { ParsehMatrixEngine.setFilter(pf) },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Verified, contentDescription = null, tint = HarmonyPalette.Emerald, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("نمایش فقط سرورهای زنده و تست‌شده (حذف لینک منسوخ)", color = HarmonyPalette.PearlText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Switch(
                            checked = st.liveOnly,
                            onCheckedChange = { ParsehMatrixEngine.setLiveOnly(it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF041219), checkedTrackColor = HarmonyPalette.Emerald),
                        )
                    }
                }
            }

            // Server Results List
            if (visibleNodes.isEmpty()) {
                item(key = "empty") {
                    HarmonyServiceCard {
                        Text(
                            text = if (st.loading) "در حال دریافت سرورها از شبکه‌های آینه‌ای..."
                            else if (st.liveOnly) "هنوز سرور زنده‌ای تست نشده — دکمهٔ «تست زنده سرورها» را بزنید یا فیلتر زنده را خاموش کنید."
                            else "سروری در این فیلتر یافت نشد؛ روی «دریافت ضد‌فیلتر» یا «+» برای افزودن منبع دلخواه بزنید.",
                            color = HarmonyPalette.MutedText,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                        )
                    }
                }
            } else {
                items(visibleNodes, key = { it.id }) { node ->
                    val statusColor = when {
                        node.latencyMs > 0 -> HarmonyPalette.Emerald
                        node.latencyMs == -2 -> HarmonyPalette.RoseCoral
                        else -> HarmonyPalette.SaffronGold
                    }
                    HarmonyServiceCard(
                        cornerRadius = 18.dp,
                        padding = 12.dp,
                        active = node.latencyMs > 0 && st.connectedTitle == node.title && isActive,
                        onClick = { connectNode(node) },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (node.latencyMs > 0) Icons.Default.CheckCircle else Icons.Default.Bolt,
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    HarmonyStatusBadge(node.protocolBadge, HarmonyPalette.Turquoise)
                                    Text(node.sourceRepo, color = HarmonyPalette.DimText, fontSize = 10.sp, maxLines = 1)
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(node.title, color = HarmonyPalette.PearlText, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(
                                text = when {
                                    node.latencyMs > 0 -> "${node.latencyMs} ms"
                                    node.latencyMs == -2 -> "آفلاین"
                                    else -> "اتصال"
                                },
                                color = statusColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = HarmonyPalette.CanvasMid,
            title = { Text("افزودن منبع سرور دلخواه", color = HarmonyPalette.PearlText, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("لینک سابسکریپشن گیت‌هاب یا هر URL حاوی vless/vmess/trojan/ss/hy2 را وارد کنید. پرسه آن را از آینه‌های ضد‌فیلتر می‌خواند.", color = HarmonyPalette.MutedText, fontSize = 12.sp)
                    OutlinedTextField(
                        value = newSourceName,
                        onValueChange = { newSourceName = it },
                        label = { Text("نام منبع (مثلاً مخزن شخصی من)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = HarmonyPalette.Turquoise,
                            focusedTextColor = HarmonyPalette.PearlText,
                            unfocusedTextColor = HarmonyPalette.PearlText,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = newSourceUrl,
                        onValueChange = { newSourceUrl = it },
                        label = { Text("https://raw.githubusercontent.com/...") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = HarmonyPalette.Turquoise,
                            focusedTextColor = HarmonyPalette.PearlText,
                            unfocusedTextColor = HarmonyPalette.PearlText,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = HarmonyPalette.Turquoise, contentColor = Color(0xFF041219)),
                    onClick = {
                        if (ParsehMatrixEngine.addCustomSource(context, newSourceName, newSourceUrl)) {
                            Toast.makeText(context, "منبع ذخیره شد — در حال دریافت...", Toast.LENGTH_SHORT).show()
                            newSourceName = ""
                            newSourceUrl = ""
                            showAddDialog = false
                            scope.launch { ParsehMatrixEngine.refreshFeeds(context) }
                        } else {
                            Toast.makeText(context, "لینک معتبر با http:// یا https:// وارد کنید", Toast.LENGTH_SHORT).show()
                        }
                    },
                ) { Text("ذخیره و دریافت") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("انصراف", color = HarmonyPalette.MutedText) }
            },
        )
    }
}
