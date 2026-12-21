package com.mlmvpn.scanner.ui.dns

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mlmvpn.scanner.engines.dns.SmartDnsManager
import com.mlmvpn.scanner.ui.LocalSystemBottomPadding
import com.mlmvpn.scanner.ui.LocalSystemTopPadding
import com.mlmvpn.scanner.ui.theme.HarmonyIconOrb
import com.mlmvpn.scanner.ui.theme.HarmonyPalette
import com.mlmvpn.scanner.ui.theme.HarmonyPillButton
import com.mlmvpn.scanner.ui.theme.HarmonyServiceCard
import com.mlmvpn.scanner.ui.theme.HarmonyStatusBadge
import kotlinx.coroutines.launch

@Composable
fun SmartDnsScreen(
    onBack: () -> Unit,
    onOpenEngine: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { SmartDnsManager.init(context) }

    val st by SmartDnsManager.state.collectAsState()
    var activeCat by remember { mutableStateOf(SmartDnsManager.Category.ANTISANCTION) }
    var customIpInput by remember(st.customIp) { mutableStateOf(st.customIp) }
    var customDohInput by remember(st.customDoh) { mutableStateOf(st.customDoh) }

    val activePreset = remember(st.activePresetId, st.customIp, st.customDoh) {
        SmartDnsManager.activeDns(context)
    }

    val filtered = remember(activeCat, st.latencies) {
        SmartDnsManager.PRESETS.filter { it.category == activeCat }.sortedWith(
            compareBy<SmartDnsManager.DnsPreset> {
                val ms = st.latencies[it.id] ?: 0
                if (ms > 0) 0 else 1
            }.thenBy { st.latencies[it.id]?.takeIf { m -> m > 0 } ?: Int.MAX_VALUE }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyPalette.CanvasBrush)
            .padding(top = LocalSystemTopPadding.current, bottom = LocalSystemBottomPadding.current),
    ) {
        // HarmonyOS Top App Bar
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
                Text("مرکز هوشمند DNS", color = HarmonyPalette.PearlText, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                Text("ایرانی، ضدتحریم، برترین‌های جهان و جفت‌سازی با VPN", color = HarmonyPalette.MutedText, fontSize = 11.sp)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(HarmonyPalette.Turquoise.copy(alpha = 0.16f))
                    .clickable(enabled = !st.testing) { scope.launch { SmartDnsManager.benchmarkAll() } }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (st.testing) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), color = HarmonyPalette.Turquoise, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Speed, contentDescription = null, tint = HarmonyPalette.Turquoise, modifier = Modifier.size(15.dp))
                    }
                    Spacer(Modifier.width(5.dp))
                    Text("تست پینگ", color = HarmonyPalette.Turquoise, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Active DNS Hero Card
            item {
                HarmonyServiceCard(active = st.enabled) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        HarmonyIconOrb(Icons.Default.Dns, if (st.enabled) HarmonyPalette.Turquoise else HarmonyPalette.SaffronGold, filled = st.enabled)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (st.enabled) activePreset.nameFa else "DNS هوشمند غیرفعال است",
                                color = HarmonyPalette.PearlText,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Text(
                                text = "${activePreset.primaryIp}  •  ${activePreset.secondaryIp}",
                                color = HarmonyPalette.Turquoise,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                        Switch(
                            checked = st.enabled,
                            onCheckedChange = { SmartDnsManager.setEnabled(context, it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF041219),
                                checkedTrackColor = HarmonyPalette.Turquoise,
                            ),
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    val pairedLabel = SmartDnsManager.PAIR_OPTIONS.firstOrNull { it.id == st.pairedEngineId }?.labelFa ?: "فقط DNS"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Link, contentDescription = null, tint = HarmonyPalette.SaffronGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("همراهی فعلی: $pairedLabel", color = HarmonyPalette.PearlText, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    }

                    if (st.pairedEngineId != "dns_only") {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(HarmonyPalette.HeroAccentBrush)
                                .clickable {
                                    SmartDnsManager.setEnabled(context, true)
                                    Toast.makeText(context, "DNS «${activePreset.nameFa}» همراه با موتور انتخاب‌شده آماده شد", Toast.LENGTH_SHORT).show()
                                    onOpenEngine(st.pairedEngineId)
                                }
                                .padding(vertical = 11.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.PowerSettingsNew, contentDescription = null, tint = Color(0xFF041219), modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("فعال‌سازی DNS و ورود به فیلترشکن جفت‌شده", color = Color(0xFF041219), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }

            // Category Pills
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SmartDnsManager.Category.entries.forEach { cat ->
                        HarmonyPillButton(
                            label = cat.labelFa,
                            selected = activeCat == cat,
                            accent = when (cat) {
                                SmartDnsManager.Category.ANTISANCTION -> HarmonyPalette.Turquoise
                                SmartDnsManager.Category.GLOBAL -> HarmonyPalette.HarmonyBlue
                                SmartDnsManager.Category.IRAN -> HarmonyPalette.Emerald
                                SmartDnsManager.Category.CUSTOM -> HarmonyPalette.SaffronGold
                            },
                            onClick = { activeCat = cat },
                        )
                    }
                }
            }

            // Custom DNS Entry
            if (activeCat == SmartDnsManager.Category.CUSTOM) {
                item {
                    HarmonyServiceCard {
                        Text("تنظیم DNS یا DoH اختصاصی", color = HarmonyPalette.PearlText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        val fieldColors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = HarmonyPalette.Turquoise,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                            focusedTextColor = HarmonyPalette.PearlText,
                            unfocusedTextColor = HarmonyPalette.PearlText,
                            focusedLabelColor = HarmonyPalette.Turquoise,
                            unfocusedLabelColor = HarmonyPalette.MutedText,
                        )
                        OutlinedTextField(
                            value = customIpInput,
                            onValueChange = { customIpInput = it },
                            label = { Text("آی‌پی DNS (مثلاً 1.1.1.1 یا 178.22.122.100)") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = customDohInput,
                            onValueChange = { customDohInput = it },
                            label = { Text("آدرس DoH اختیاری (https://.../dns-query)") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(12.dp))
                        HarmonyPillButton(
                            label = "ذخیره و فعال‌سازی DNS دلخواه",
                            selected = true,
                            accent = HarmonyPalette.SaffronGold,
                            onClick = {
                                if (customIpInput.isBlank() && customDohInput.isBlank()) {
                                    Toast.makeText(context, "حداقل یک آی‌پی یا آدرس DoH وارد کنید", Toast.LENGTH_SHORT).show()
                                } else {
                                    SmartDnsManager.setCustom(context, customIpInput, customDohInput)
                                    Toast.makeText(context, "DNS اختصاصی فعال شد", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            } else {
                items(filtered, key = { it.id }) { p ->
                    val sel = st.activePresetId == p.id && st.enabled
                    val ping = st.latencies[p.id]
                    HarmonyServiceCard(
                        active = sel,
                        padding = 14.dp,
                        onClick = { SmartDnsManager.selectPreset(context, p.id) },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(p.nameFa, color = HarmonyPalette.PearlText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.width(8.dp))
                                    HarmonyStatusBadge(p.badge, if (sel) HarmonyPalette.Turquoise else HarmonyPalette.SaffronGold)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(p.descFa, color = HarmonyPalette.MutedText, fontSize = 11.sp)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${p.primaryIp}  •  ${p.secondaryIp}" + (if (p.dohUrl.isNotBlank()) "  •  DoH" else ""),
                                    color = HarmonyPalette.Turquoise.copy(alpha = 0.85f),
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                if (sel) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = HarmonyPalette.Turquoise, modifier = Modifier.size(22.dp))
                                }
                                if (ping != null) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = if (ping > 0) "${ping} ms" else "قطع",
                                        color = if (ping > 0) HarmonyPalette.Emerald else HarmonyPalette.RoseCoral,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // VPN Pairing Section
            item {
                Spacer(Modifier.height(6.dp))
                Text(
                    "انتخاب فیلترشکن همراه با این DNS",
                    color = HarmonyPalette.PearlText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            item {
                HarmonyServiceCard(padding = 10.dp) {
                    SmartDnsManager.PAIR_OPTIONS.forEachIndexed { idx, opt ->
                        val chosen = st.pairedEngineId == opt.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (chosen) HarmonyPalette.Turquoise.copy(alpha = 0.12f) else Color.Transparent)
                                .clickable { SmartDnsManager.setPairedEngine(context, opt.id) }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = chosen,
                                onClick = { SmartDnsManager.setPairedEngine(context, opt.id) },
                                colors = RadioButtonDefaults.colors(selectedColor = HarmonyPalette.Turquoise),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = opt.labelFa,
                                color = if (chosen) HarmonyPalette.Turquoise else HarmonyPalette.PearlText,
                                fontSize = 13.sp,
                                fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                        if (idx < SmartDnsManager.PAIR_OPTIONS.lastIndex) {
                            Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(0.5.dp).background(Color.White.copy(alpha = 0.08f)))
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
