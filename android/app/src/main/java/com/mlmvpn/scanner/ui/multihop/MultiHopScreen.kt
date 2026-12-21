package com.mlmvpn.scanner.ui.multihop

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.mlmvpn.scanner.engines.multihop.MultiHopManager
import com.mlmvpn.scanner.ui.LocalSystemBottomPadding
import com.mlmvpn.scanner.ui.LocalSystemTopPadding
import com.mlmvpn.scanner.ui.theme.HarmonyIconOrb
import com.mlmvpn.scanner.ui.theme.HarmonyPalette
import com.mlmvpn.scanner.ui.theme.HarmonyServiceCard
import com.mlmvpn.scanner.ui.theme.HarmonyStatusBadge
import com.mlmvpn.scanner.utils.LocalPort
import com.mlmvpn.scanner.utils.NetworkSettings
import com.mlmvpn.scanner.utils.SafeStart
import kotlinx.coroutines.launch

@Composable
fun MultiHopScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { MultiHopManager.init(context) }

    val st by MultiHopManager.state.collectAsState()
    val vpnPhase by MyVpnService.connectionPhaseFlow.collectAsState()
    val vpnNode by MyVpnService.connectedNodeIdFlow.collectAsState()
    val isOurs = vpnNode == MultiHopManager.NODE_ID
    val isActive = isOurs && vpnPhase == MyVpnService.Phase.CONNECTED
    val isBusy = st.busy || (isOurs && vpnPhase == MyVpnService.Phase.CONNECTING)

    var pendingJson by remember { mutableStateOf<String?>(null) }

    fun startChain(json: String) {
        val intent = Intent(context, MyVpnService::class.java).apply {
            putExtra("NODE_URI", json)
            putExtra("NODE_ID", MultiHopManager.NODE_ID)
            putExtra("MTU_PROFILE", NetworkSettings.Method.V2RAY.id)
            putExtra("PROXY_MODE", NetworkSettings.proxyMode(context))
            putExtra("LOCAL_PORT", LocalPort.getString(context))
        }
        SafeStart.service(context, intent)
    }

    val vpnPrepare = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            pendingJson?.let { startChain(it) }
        }
        pendingJson = null
    }

    fun toggleChain() {
        if (isActive || (isOurs && vpnPhase == MyVpnService.Phase.CONNECTING)) {
            SafeStart.service(context, Intent(context, MyVpnService::class.java).apply { action = "STOP" })
            return
        }
        ScanGuard.run(ScanGuard.Reason.CONNECT_VPN) {
            scope.launch {
                val cfg = MultiHopManager.buildChainedConfigJson(context, LocalPort.get(context))
                if (cfg == null) {
                    Toast.makeText(context, "ساخت زنجیره ناموفق بود؛ گزینه‌های پل را بررسی کنید", Toast.LENGTH_LONG).show()
                    return@launch
                }
                val prep = try { VpnService.prepare(context) } catch (_: Exception) { null }
                if (prep != null) {
                    pendingJson = cfg
                    vpnPrepare.launch(prep)
                } else {
                    startChain(cfg)
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyPalette.CanvasBrush)
            .padding(top = LocalSystemTopPadding.current, bottom = LocalSystemBottomPadding.current),
    ) {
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
            Column {
                Text("اتصال زنجیره‌ای چندپل (۲پل / ۳پل)", color = HarmonyPalette.PearlText, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Text("عبور همزمان ترافیک از ۲ یا ۳ VPN تو در تو برای حداکثر پایداری", color = HarmonyPalette.MutedText, fontSize = 11.sp)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                HarmonyServiceCard(active = isActive, onClick = { if (!st.busy) toggleChain() }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (isActive) HarmonyPalette.Turquoise.copy(alpha = 0.22f) else HarmonyPalette.SaffronGold.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(26.dp), color = HarmonyPalette.Turquoise, strokeWidth = 2.5.dp)
                            } else {
                                Icon(Icons.Default.PowerSettingsNew, contentDescription = null, tint = if (isActive) HarmonyPalette.Turquoise else HarmonyPalette.SaffronGold, modifier = Modifier.size(28.dp))
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    isActive -> "تونل چندپل پرسه فعال است"
                                    isBusy -> "در حال برقراری زنجیره..."
                                    else -> "شروع اتصال زنجیره‌ای"
                                },
                                color = HarmonyPalette.PearlText,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(st.statusText, color = HarmonyPalette.MutedText, fontSize = 11.sp, lineHeight = 17.sp)
                        }
                    }
                }
            }

            item {
                HopPickerCard(
                    titleFa = "پل اول (ورودی — عبور از فیلتر اپراتور)",
                    stepLabel = "HOP 1",
                    accent = HarmonyPalette.Turquoise,
                    selectedId = st.hop1,
                    customValue = st.custom1,
                    onSelect = { id -> MultiHopManager.setHop(context, 1, id) },
                    onCustomChange = { v -> MultiHopManager.setHop(context, 1, "custom", v) },
                )
            }
            item {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.ArrowDownward, contentDescription = null, tint = HarmonyPalette.SaffronGold, modifier = Modifier.size(20.dp))
                }
            }
            item {
                HopPickerCard(
                    titleFa = "پل دوم (میانی — تونل داخلی روی پل اول)",
                    stepLabel = "HOP 2",
                    accent = HarmonyPalette.HarmonyBlue,
                    selectedId = st.hop2,
                    customValue = st.custom2,
                    onSelect = { id -> MultiHopManager.setHop(context, 2, id) },
                    onCustomChange = { v -> MultiHopManager.setHop(context, 2, "custom", v) },
                )
            }
            item {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.ArrowDownward, contentDescription = null, tint = HarmonyPalette.Amethyst, modifier = Modifier.size(20.dp))
                }
            }
            item {
                HopPickerCard(
                    titleFa = "پل سوم (خروجی اختیاری — حالت ۳پل فوق‌امن)",
                    stepLabel = "HOP 3",
                    accent = HarmonyPalette.Amethyst,
                    selectedId = st.hop3,
                    customValue = st.custom3,
                    onSelect = { id -> MultiHopManager.setHop(context, 3, id) },
                    onCustomChange = { v -> MultiHopManager.setHop(context, 3, "custom", v) },
                )
            }
            item {
                HarmonyServiceCard(padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        HarmonyIconOrb(Icons.Default.Layers, HarmonyPalette.SaffronGold, size = 38.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "زنجیره‌سازی واقعی از طریق `dialerProxy` هستهٔ Xray 26 انجام می‌شود و با سپر پیش‌فرض ضدتحریم و DNS هوشمند پرسه هماهنگ است.",
                            color = HarmonyPalette.MutedText,
                            fontSize = 11.sp,
                            lineHeight = 17.sp,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun HopPickerCard(
    titleFa: String,
    stepLabel: String,
    accent: Color,
    selectedId: String,
    customValue: String,
    onSelect: (String) -> Unit,
    onCustomChange: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val cur = MultiHopManager.HOP_OPTIONS.firstOrNull { it.id == selectedId } ?: MultiHopManager.HOP_OPTIONS.first()

    HarmonyServiceCard(active = cur.kind != MultiHopManager.Kind.NONE) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HarmonyStatusBadge(stepLabel, accent)
            Spacer(Modifier.width(8.dp))
            Text(titleFa, color = HarmonyPalette.PearlText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(10.dp))
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(0.8.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                    .clickable { expanded = true }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(cur.labelFa, color = HarmonyPalette.PearlText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                HarmonyStatusBadge(cur.badge, accent)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                MultiHopManager.HOP_OPTIONS.forEach { opt ->
                    DropdownMenuItem(
                        text = { Text("${opt.labelFa}  [${opt.badge}]") },
                        onClick = {
                            onSelect(opt.id)
                            expanded = false
                        },
                    )
                }
            }
        }
        if (cur.kind == MultiHopManager.Kind.CUSTOM_URI) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = customValue,
                onValueChange = onCustomChange,
                label = { Text("vless:// یا vmess:// یا trojan:// یا ss://") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                    focusedTextColor = HarmonyPalette.PearlText,
                    unfocusedTextColor = HarmonyPalette.PearlText,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Compact 1-tap button usable inside ANY VPN engine screen to configure 2-hop / 3-hop chaining. */
@Composable
fun MultiHopQuickBar(
    onOpenMultiHop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    HarmonyServiceCard(
        active = false,
        cornerRadius = 18.dp,
        padding = 12.dp,
        onClick = onOpenMultiHop,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HarmonyIconOrb(Icons.Default.Layers, HarmonyPalette.SaffronGold, size = 34.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("اتصال دوبل / سوبل (زنجیره ۲پل یا ۳پل)", color = HarmonyPalette.PearlText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("این اتصال را با یک یا دو فیلترشکن دیگر ترکیب کنید", color = HarmonyPalette.MutedText, fontSize = 10.sp)
            }
            HarmonyStatusBadge("۲/۳ پل", HarmonyPalette.Turquoise)
        }
    }
}
