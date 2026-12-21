package com.mlmvpn.scanner.ui.onboarding

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.mlmvpn.scanner.ui.LocalSystemBottomPadding
import com.mlmvpn.scanner.ui.LocalSystemTopPadding
import com.mlmvpn.scanner.ui.theme.HarmonyIconOrb
import com.mlmvpn.scanner.ui.theme.HarmonyPalette
import com.mlmvpn.scanner.ui.theme.HarmonyPillButton
import com.mlmvpn.scanner.ui.theme.HarmonyServiceCard
import com.mlmvpn.scanner.ui.theme.HarmonyStatusBadge

private data class ServicePortal(
    val id: String,
    val titleFa: String,
    val badge: String,
    val descFa: String,
    val stepsFa: String,
    val signupUrl: String,
    val tokenUrl: String?,
    val icon: ImageVector,
    val accent: Color,
    val targetScreenId: String?,
)

private val SERVICE_PORTALS = listOf(
    ServicePortal(
        id = "cloudflare",
        titleFa = "ثبت‌نام و توکن کلودفلر (Cloudflare)",
        badge = "WORKERS • FREE",
        descFa = "ساخت اکانت رایگان برای سپر کلودفلر، پنل‌های ابری BPB/EDG/Netra و DNS اختصاصی",
        stepsFa = "۱) ثبت‌نام یا ورود  ۲) رفتن به API Tokens  ۳) کپی کردن توکن در بخش «ابری» پرسه",
        signupUrl = "https://dash.cloudflare.com/sign-up",
        tokenUrl = "https://dash.cloudflare.com/profile/api-tokens",
        icon = Icons.Default.Cloud,
        accent = Color(0xFFF6821F),
        targetScreenId = "cloud",
    ),
    ServicePortal(
        id = "warp",
        titleFa = "ثبت‌نام و ساخت هویت وارپ (WARP)",
        badge = "1-TAP ON DEVICE",
        descFa = "ثبت‌نام مستقیم کلید WireGuard/MASQUE کلودفلر بدون خروج از پرسه و بدون ایمیل",
        stepsFa = "وارد بخش وایرگارد یا وارپ شوید؛ پرسه به‌صورت خودکار هویت X25519 می‌سازد.",
        signupUrl = "https://one.one.one.one/",
        tokenUrl = null,
        icon = Icons.Default.Bolt,
        accent = HarmonyPalette.Turquoise,
        targetScreenId = "warp",
    ),
    ServicePortal(
        id = "gscript",
        titleFa = "راه‌اندازی گوگل اپس اسکریپت (GST)",
        badge = "GOOGLE SCRIPT",
        descFa = "ساخت رله رایگان روی سرورهای گوگل برای مواقع قطعی شدید اینترنت",
        stepsFa = "۱) ورود به اکانت گوگل داخل همین صفحه  ۲) ایجاد پروژه جدید  ۳) اتصال در بخش اضطراری گوگل اسکریپت",
        signupUrl = "https://script.google.com/home",
        tokenUrl = "https://script.google.com/home/start",
        icon = Icons.Default.Code,
        accent = HarmonyPalette.RoseCoral,
        targetScreenId = "emergency_2",
    ),
    ServicePortal(
        id = "github",
        titleFa = "ثبت‌نام گیت‌هاب و تونل گیت‌هاب",
        badge = "GITHUB RELAY",
        descFa = "ساخت اکانت گیت‌هاب و توکن برای تونل گیت‌هاب و میزبانی لیست سرورهای شخصی",
        stepsFa = "۱) ورود یا ساخت حساب  ۲) ساخت Classic Token در بخش Developer Settings",
        signupUrl = "https://github.com/signup",
        tokenUrl = "https://github.com/settings/tokens",
        icon = Icons.Default.Language,
        accent = Color(0xFF94A3B8),
        targetScreenId = "github",
    ),
    ServicePortal(
        id = "proton",
        titleFa = "ثبت‌نام پروتون رایگان (Proton VPN)",
        badge = "FREE WIREGUARD",
        descFa = "ایجاد حساب رایگان پروتون و دریافت کانفیگ‌های رسمی WireGuard سوئیس/هلند/ژاپن",
        stepsFa = "۱) ساخت حساب رایگان  ۲) دانلود کانفیگ WireGuard و انتقال به بخش پروتون پرسه",
        signupUrl = "https://account.proton.me/signup?plan=free",
        tokenUrl = "https://account.proton.me/u/0/vpn/WireGuard",
        icon = Icons.Default.Security,
        accent = HarmonyPalette.Amethyst,
        targetScreenId = "proton",
    ),
    ServicePortal(
        id = "windscribe",
        titleFa = "ثبت‌نام ویندسکرایب (Windscribe)",
        badge = "10GB/MO FREE",
        descFa = "ساخت اکانت رایگان ویندسکرایب برای پروتکل‌های Stealth و WStunnel",
        stepsFa = "۱) ثبت‌نام رایگان در صفحه زیر  ۲) وارد کردن نام کاربری و رمز در بخش ویندسکرایب پرسه",
        signupUrl = "https://windscribe.com/signup",
        tokenUrl = null,
        icon = Icons.Default.Public,
        accent = HarmonyPalette.HarmonyBlue,
        targetScreenId = "windscribe",
    ),
    ServicePortal(
        id = "geph",
        titleFa = "ثبت‌نام گف ۵ (Geph)",
        badge = "BLINDED BRIDGE",
        descFa = "ساخت اکانت گف برای عبور از فایروال‌های سنگین با پل‌های اختصاصی",
        stepsFa = "۱) ایجاد حساب کاربری  ۲) ورود در بخش Geph پرسه",
        signupUrl = "https://geph.io/en/",
        tokenUrl = null,
        icon = Icons.Default.VpnKey,
        accent = HarmonyPalette.Emerald,
        targetScreenId = "geph",
    ),
    ServicePortal(
        id = "urnetwork",
        titleFa = "ثبت‌نام URnetwork",
        badge = "DECENTRALIZED",
        descFa = "دریافت حساب رایگان غیرمتمرکز برای خروج همزمان از چند کشور",
        stepsFa = "مستقیم وارد بخش URnetwork شوید تا اکانت شما در ۱ ثانیه ساخته شود.",
        signupUrl = "https://ur.io/",
        tokenUrl = null,
        icon = Icons.Default.OpenInBrowser,
        accent = HarmonyPalette.SaffronGold,
        targetScreenId = "urnetwork",
    ),
)

/**
 * In-App Unified Registration & Service Onboarding Hub («مرکز ثبت‌نام درون‌برنامه‌ای پرسه»).
 * Hosts an embedded WebView browser (no leaving Parseh!) with guided steps and quick-jump buttons.
 */
@Composable
fun ServiceHubScreen(
    onBack: () -> Unit,
    onOpenEngine: (String) -> Unit = {},
) {
    val context = LocalContext.current
    var activeWebUrl by remember { mutableStateOf<String?>(null) }
    var activeWebTitle by remember { mutableStateOf("") }

    if (activeWebUrl != null) {
        InAppPortalBrowser(
            title = activeWebTitle,
            initialUrl = activeWebUrl!!,
            onClose = { activeWebUrl = null },
        )
        return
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
                Text("مرکز ثبت‌نام و اتصال سرویس‌ها", color = HarmonyPalette.PearlText, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                Text("ثبت‌نام کلودفلر، وارپ، گوگل اسکریپت، گیت‌هاب و پروتون بدون خروج از پرسه", color = HarmonyPalette.MutedText, fontSize = 11.sp)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                HarmonyServiceCard(active = true) {
                    Text("همه‌چیز داخل همین برنامه انجام می‌شود", color = HarmonyPalette.PearlText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "روی دکمهٔ ثبت‌نام هر سرویس بزنید تا صفحهٔ رسمی داخل مرورگر امن درون‌برنامه‌ای پرسه باز شود. اگر قبلاً VPN پرسه را روشن کرده باشید، سایت‌های تحریمی نیز مستقیم باز می‌شوند.",
                        color = HarmonyPalette.MutedText,
                        fontSize = 12.sp,
                        lineHeight = 19.sp,
                    )
                }
            }

            items(SERVICE_PORTALS, key = { it.id }) { portal ->
                HarmonyServiceCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        HarmonyIconOrb(portal.icon, portal.accent)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(portal.titleFa, color = HarmonyPalette.PearlText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(8.dp))
                                HarmonyStatusBadge(portal.badge, portal.accent)
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(portal.descFa, color = HarmonyPalette.MutedText, fontSize = 11.sp, lineHeight = 17.sp)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.05f))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        Text(portal.stepsFa, color = HarmonyPalette.PearlText.copy(alpha = 0.85f), fontSize = 11.sp, lineHeight = 17.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        HarmonyPillButton(
                            label = "ثبت‌نام درون‌برنامه",
                            selected = true,
                            accent = portal.accent,
                            onClick = {
                                activeWebTitle = portal.titleFa
                                activeWebUrl = portal.signupUrl
                            },
                            modifier = Modifier.weight(1f),
                        )
                        if (portal.tokenUrl != null) {
                            HarmonyPillButton(
                                label = "ساخت توکن / کلید",
                                accent = HarmonyPalette.SaffronGold,
                                onClick = {
                                    activeWebTitle = portal.titleFa
                                    activeWebUrl = portal.tokenUrl
                                },
                                modifier = Modifier.weight(1f),
                            )
                        } else if (portal.targetScreenId != null) {
                            HarmonyPillButton(
                                label = "ورود به بخش سرویس",
                                accent = HarmonyPalette.Turquoise,
                                onClick = { onOpenEngine(portal.targetScreenId) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    if (portal.tokenUrl != null && portal.targetScreenId != null) {
                        Spacer(Modifier.height(6.dp))
                        HarmonyPillButton(
                            label = "رفتن به صفحهٔ اتصال در پرسه",
                            accent = HarmonyPalette.Turquoise,
                            onClick = { onOpenEngine(portal.targetScreenId) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun InAppPortalBrowser(
    title: String,
    initialUrl: String,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var progress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyPalette.CanvasTop)
            .padding(top = LocalSystemTopPadding.current, bottom = LocalSystemBottomPadding.current),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(HarmonyPalette.CardSurfaceBot)
                .border(0.5.dp, Color.White.copy(alpha = 0.12f))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.10f))
                    .clickable { onClose() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Close, contentDescription = "بستن", tint = HarmonyPalette.PearlText, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = HarmonyPalette.PearlText, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(currentUrl, color = HarmonyPalette.Turquoise, fontSize = 10.sp, maxLines = 1)
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .clickable {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("url", currentUrl))
                        Toast.makeText(context, "آدرس کپی شد", Toast.LENGTH_SHORT).show()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = "کپی", tint = HarmonyPalette.SaffronGold, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .clickable { webViewRef?.reload() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "بارگذاری مجدد", tint = HarmonyPalette.Turquoise, modifier = Modifier.size(16.dp))
            }
        }
        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = progress / 100f,
                color = HarmonyPalette.Turquoise,
                trackColor = Color.Transparent,
                modifier = Modifier.fillMaxWidth().height(2.5.dp),
            )
        }
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    settings.loadsImagesAutomatically = true
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (!url.isNullOrBlank()) currentUrl = url
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            progress = newProgress
                        }
                    }
                    loadUrl(initialUrl)
                    webViewRef = this
                }
            },
            modifier = Modifier.fillMaxSize().weight(1f),
        )
    }
}
