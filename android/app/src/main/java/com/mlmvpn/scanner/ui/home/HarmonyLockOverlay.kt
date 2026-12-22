package com.mlmvpn.scanner.ui.home

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.preference.PreferenceManager
import com.mlmvpn.scanner.ui.theme.HarmonyPalette
import com.mlmvpn.scanner.ui.theme.HarmonyPillButton
import com.mlmvpn.scanner.ui.theme.harmonyPressZoom
import kotlinx.coroutines.delay
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot

/**
 * Optional HarmonyOS NEXT frosted Lock Screen with 3x3 Pattern Lock + 4-digit PIN Lock.
 * Credentials are stored strictly as salted SHA-256 digests in SharedPreferences.
 * Default is OFF so users are never locked out until they explicitly enable it.
 */
object HarmonyLockStore {
    private const val KEY_MODE = "parseh_lock_mode_v1" // "none" | "pin" | "pattern"
    private const val KEY_HASH = "parseh_lock_hash_v1"
    private const val SALT = "parseh_harmony_lock_salt_v411:"

    private fun sha256(secret: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest((SALT + secret).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    fun mode(context: Context): String =
        PreferenceManager.getDefaultSharedPreferences(context).getString(KEY_MODE, "none") ?: "none"

    fun isEnabled(context: Context): Boolean =
        mode(context) != "none" &&
            !PreferenceManager.getDefaultSharedPreferences(context).getString(KEY_HASH, "").isNullOrBlank()

    fun setPin(context: Context, pin: String) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putString(KEY_MODE, "pin")
            .putString(KEY_HASH, sha256("pin:$pin"))
            .apply()
    }

    fun setPattern(context: Context, dots: List<Int>) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putString(KEY_MODE, "pattern")
            .putString(KEY_HASH, sha256("pat:${dots.joinToString("-")}"))
            .apply()
    }

    fun clear(context: Context) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putString(KEY_MODE, "none")
            .remove(KEY_HASH)
            .apply()
    }

    fun verifyPin(context: Context, pin: String): Boolean {
        val saved = PreferenceManager.getDefaultSharedPreferences(context).getString(KEY_HASH, "") ?: ""
        return saved.isNotBlank() && saved == sha256("pin:$pin")
    }

    fun verifyPattern(context: Context, dots: List<Int>): Boolean {
        val saved = PreferenceManager.getDefaultSharedPreferences(context).getString(KEY_HASH, "") ?: ""
        return saved.isNotBlank() && saved == sha256("pat:${dots.joinToString("-")}")
    }
}

@Composable
fun HarmonyLockGate(
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    var locked by remember { mutableStateOf(HarmonyLockStore.isEnabled(context)) }
    val mode = remember(locked) { HarmonyLockStore.mode(context) }

    Box(Modifier.fillMaxSize()) {
        content()
        AnimatedVisibility(
            visible = locked,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            HarmonyLockScreen(
                mode = mode,
                setupMode = false,
                onUnlocked = { locked = false },
                onCancel = {},
            )
        }
    }
}

@Composable
fun HarmonyLockSetupOverlay(
    onDismiss: () -> Unit,
    onChanged: () -> Unit,
) {
    val context = LocalContext.current
    var chosenMode by remember { mutableStateOf<String?>(null) }
    val enabled = HarmonyLockStore.isEnabled(context)

    if (chosenMode != null) {
        HarmonyLockScreen(
            mode = chosenMode!!,
            setupMode = true,
            onUnlocked = {
                chosenMode = null
                onChanged()
                onDismiss()
            },
            onCancel = { chosenMode = null },
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF062348).copy(alpha = 0.72f))
            .clickable { onDismiss() }
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(30.dp))
                .background(HarmonyPalette.ShadeBrush)
                .border(1.1.dp, HarmonyPalette.CardBorderLit, RoundedCornerShape(30.dp))
                .clickable(enabled = false) {}
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(if (enabled) Icons.Default.Lock else Icons.Default.LockOpen, null, tint = HarmonyPalette.Turquoise)
                    Text("قفل برنامه و پترن", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.18f))
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Default.Close, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
            }
            Text(
                text = if (enabled) "قفل امنیتی پرسه هم‌اکنون فعال است (${if (HarmonyLockStore.mode(context) == "pattern") "الگو" else "پین کد"})."
                else "برای محافظت از صفحهٔ اصلی و تنظیمات پرسه می‌توانید پترن یا رمز ۴ رقمی بگذارید.",
                color = HarmonyPalette.MutedText,
                fontSize = 12.sp,
                lineHeight = 19.sp,
            )
            HarmonyPillButton("تنظیم قفل الگو (Pattern)", icon = Icons.Default.GridOn, selected = true, accent = HarmonyPalette.HarmonyBlue, modifier = Modifier.fillMaxWidth()) {
                chosenMode = "pattern"
            }
            HarmonyPillButton("تنظیم رمز عددی ۴ رقمی (PIN)", icon = Icons.Default.Pin, selected = true, accent = HarmonyPalette.TurquoiseDeep, modifier = Modifier.fillMaxWidth()) {
                chosenMode = "pin"
            }
            if (enabled) {
                HarmonyPillButton("غیرفعال کردن قفل برنامه", icon = Icons.Default.LockOpen, accent = HarmonyPalette.HarmonyOrange, modifier = Modifier.fillMaxWidth()) {
                    HarmonyLockStore.clear(context)
                    Toast.makeText(context, "قفل برنامه غیرفعال شد", Toast.LENGTH_SHORT).show()
                    onChanged()
                    onDismiss()
                }
            }
        }
    }
}

@Composable
private fun HarmonyLockScreen(
    mode: String,
    setupMode: Boolean,
    onUnlocked: () -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val region by HarmonyRegionIntel.state.collectAsState()
    var nowTime by remember { mutableStateOf("") }
    var nowDate by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val tf = SimpleDateFormat("HH:mm", Locale.getDefault())
        val df = SimpleDateFormat("EEEE, d MMM", Locale.getDefault())
        while (true) {
            val d = Date()
            nowTime = tf.format(d)
            nowDate = df.format(d)
            delay(15_000L)
        }
    }

    var pin by remember { mutableStateOf("") }
    var firstSetupSecret by remember { mutableStateOf<String?>(null) }
    var hint by remember {
        mutableStateOf(
            when {
                setupMode && mode == "pattern" -> "الگوی جدید (حداقل ۴ نقطه) را بکشید"
                setupMode -> "رمز ۴ رقمی جدید را وارد کنید"
                mode == "pattern" -> "برای ورود، الگوی پرسه را رسم کنید"
                else -> "رمز ۴ رقمی پرسه را وارد کنید"
            }
        )
    }
    var isError by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyPalette.CanvasBrush)
            .padding(horizontal = 24.dp, vertical = 38.dp),
    ) {
        if (setupMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.20f))
                    .clickable { onCancel() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Close, contentDescription = "بستن", tint = Color.White)
            }
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // HarmonyOS NEXT Lock Clock + VPN-Region Weather Pill
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 18.dp)) {
                Text(nowTime, color = Color.White, fontSize = 62.sp, fontWeight = FontWeight.ExtraBold)
                Text(nowDate, color = Color.White.copy(alpha = 0.86f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                if (region.city.isNotBlank() || region.tempC != null) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.20f))
                            .border(0.9.dp, Color.White.copy(alpha = 0.42f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(region.conditionIcon, fontSize = 14.sp)
                        Text(
                            "${region.flag} ${region.city} ${region.tempC?.let { "${it}°C" } ?: ""}",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    hint,
                    color = if (isError) Color(0xFFFFD1C1) else Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(18.dp))

                if (mode == "pattern") {
                    PatternPad(
                        isError = isError,
                        onPatternComplete = { dots ->
                            if (dots.size < 4) {
                                isError = true
                                hint = "حداقل ۴ نقطه را به هم وصل کنید"
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                return@PatternPad
                            }
                            if (setupMode) {
                                val encoded = dots.joinToString("-")
                                if (firstSetupSecret == null) {
                                    firstSetupSecret = encoded
                                    isError = false
                                    hint = "الگو را یک بار دیگر برای تأیید رسم کنید"
                                } else if (firstSetupSecret == encoded) {
                                    HarmonyLockStore.setPattern(context, dots)
                                    Toast.makeText(context, "قفل الگوی پرسه ذخیره شد", Toast.LENGTH_SHORT).show()
                                    onUnlocked()
                                } else {
                                    firstSetupSecret = null
                                    isError = true
                                    hint = "الگوها یکسان نبودند؛ دوباره تلاش کنید"
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            } else {
                                if (HarmonyLockStore.verifyPattern(context, dots)) {
                                    isError = false
                                    onUnlocked()
                                } else {
                                    isError = true
                                    hint = "الگو اشتباه است"
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            }
                        },
                    )
                } else {
                    // PIN Dots
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        repeat(4) { i ->
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isError -> HarmonyPalette.HarmonyOrange
                                            i < pin.length -> Color.White
                                            else -> Color.White.copy(alpha = 0.25f)
                                        }
                                    )
                                    .border(1.2.dp, Color.White.copy(alpha = 0.65f), CircleShape),
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                    val keys = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("", "0", "del"))
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        keys.forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                                row.forEach { key ->
                                    if (key.isEmpty()) {
                                        Spacer(Modifier.size(72.dp))
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(72.dp)
                                                .harmonyPressZoom(targetScale = 1.12f)
                                                .clip(CircleShape)
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.14f))
                                                    )
                                                )
                                                .border(1.dp, Color.White.copy(alpha = 0.44f), CircleShape)
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    isError = false
                                                    if (key == "del") {
                                                        pin = pin.dropLast(1)
                                                    } else if (pin.length < 4) {
                                                        pin += key
                                                        if (pin.length == 4) {
                                                            if (setupMode) {
                                                                if (firstSetupSecret == null) {
                                                                    firstSetupSecret = pin
                                                                    pin = ""
                                                                    hint = "رمز ۴ رقمی را دوباره وارد کنید"
                                                                } else if (firstSetupSecret == pin) {
                                                                    HarmonyLockStore.setPin(context, pin)
                                                                    Toast.makeText(context, "رمز ۴ رقمی پرسه ذخیره شد", Toast.LENGTH_SHORT).show()
                                                                    onUnlocked()
                                                                } else {
                                                                    firstSetupSecret = null
                                                                    pin = ""
                                                                    isError = true
                                                                    hint = "رمزها یکسان نبودند؛ دوباره تلاش کنید"
                                                                }
                                                            } else {
                                                                if (HarmonyLockStore.verifyPin(context, pin)) {
                                                                    onUnlocked()
                                                                } else {
                                                                    pin = ""
                                                                    isError = true
                                                                    hint = "رمز اشتباه است"
                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                }
                                                            }
                                                        }
                                                    }
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (key == "del") {
                                                Icon(Icons.Default.Backspace, null, tint = Color.White, modifier = Modifier.size(22.dp))
                                            } else {
                                                Text(key, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun PatternPad(
    isError: Boolean,
    onPatternComplete: (List<Int>) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    val selected = remember { mutableStateListOf<Int>() }
    var finger by remember { mutableStateOf<Offset?>(null) }

    fun dotCenter(index: Int, s: IntSize): Offset {
        val col = index % 3
        val row = index / 3
        val stepX = s.width / 3f
        val stepY = s.height / 3f
        return Offset(stepX * (col + 0.5f), stepY * (row + 0.5f))
    }

    Canvas(
        modifier = Modifier
            .size(264.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(28.dp))
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { pos ->
                        selected.clear()
                        finger = pos
                        val hitR = minOf(size.width, size.height) / 6f
                        for (i in 0 until 9) {
                            if (hypot(pos.x - dotCenter(i, size).x, pos.y - dotCenter(i, size).y) < hitR) {
                                selected.add(i)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                break
                            }
                        }
                    },
                    onDrag = { change, _ ->
                        val pos = change.position
                        finger = pos
                        val hitR = minOf(size.width, size.height) / 6.2f
                        for (i in 0 until 9) {
                            if (i !in selected && hypot(pos.x - dotCenter(i, size).x, pos.y - dotCenter(i, size).y) < hitR) {
                                selected.add(i)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    },
                    onDragEnd = {
                        val copy = selected.toList()
                        finger = null
                        selected.clear()
                        if (copy.isNotEmpty()) onPatternComplete(copy)
                    },
                    onDragCancel = {
                        finger = null
                        selected.clear()
                    },
                )
            },
    ) {
        val lineColor = if (isError) HarmonyPalette.HarmonyOrange else Color.White
        if (selected.isNotEmpty()) {
            val path = Path()
            val first = dotCenter(selected.first(), size)
            path.moveTo(first.x, first.y)
            for (i in 1 until selected.size) {
                val pt = dotCenter(selected[i], size)
                path.lineTo(pt.x, pt.y)
            }
            finger?.let { path.lineTo(it.x, it.y) }
            drawPath(
                path = path,
                color = lineColor.copy(alpha = 0.85f),
                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
        for (i in 0 until 9) {
            val c = dotCenter(i, size)
            val active = i in selected
            drawCircle(
                color = if (active) lineColor.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.14f),
                radius = if (active) 24.dp.toPx() else 14.dp.toPx(),
                center = c,
            )
            drawCircle(
                color = if (active) lineColor else Color.White.copy(alpha = 0.88f),
                radius = if (active) 8.5.dp.toPx() else 6.dp.toPx(),
                center = c,
            )
        }
    }
}
