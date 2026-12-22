package com.mlmvpn.scanner.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mlmvpn.scanner.R
import com.mlmvpn.scanner.ui.theme.HarmonyPalette
import kotlinx.coroutines.delay

object IntroState {
    @Volatile var played: Boolean = false
}

/**
 * Parseh v4.0 (پرسه) Launch Splash — Liquid Glass Portrait & HarmonyOS Halo Animation.
 * Fully replaces the legacy MLM "M" rocket intro.
 */
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val iconScale = remember { Animatable(0.76f) }
    val iconAlpha = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val exitAlpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        iconAlpha.animateTo(1f, tween(420))
        iconScale.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
        textAlpha.animateTo(1f, tween(420))
        delay(680)
        exitAlpha.animateTo(0f, tween(320))
        onFinished()
    }

    val loop = rememberInfiniteTransition(label = "parseh_splash_loop")
    val ringExpand by loop.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
        label = "ring",
    )
    val ringAlpha by loop.animateFloat(
        initialValue = 0.52f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
        label = "ring_a",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .alpha(exitAlpha.value)
            .background(HarmonyPalette.CanvasBrush),
        contentAlignment = Alignment.Center,
    ) {
        // Subtle radial ambient glow matching the Parseh portrait palette
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height * 0.44f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        HarmonyPalette.Turquoise.copy(alpha = 0.19f),
                        HarmonyPalette.SaffronGold.copy(alpha = 0.08f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = size.minDimension * 0.72f,
                ),
                center = center,
                radius = size.minDimension * 0.72f,
            )
            // Expanding liquid-glass aura ring
            drawCircle(
                color = HarmonyPalette.Turquoise.copy(alpha = ringAlpha * iconAlpha.value),
                radius = 96.dp.toPx() * ringExpand,
                center = center,
                style = Stroke(width = 1.8.dp.toPx()),
            )
            drawCircle(
                color = HarmonyPalette.SaffronGold.copy(alpha = (ringAlpha * 0.65f) * iconAlpha.value),
                radius = 84.dp.toPx() * (0.95f + (ringExpand - 0.85f) * 0.6f),
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 32.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(168.dp)
                    .scale(iconScale.value)
                    .alpha(iconAlpha.value)
                    .clip(CircleShape)
                    .border(
                        width = 2.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                HarmonyPalette.Turquoise.copy(alpha = 0.90f),
                                Color.White.copy(alpha = 0.45f),
                                HarmonyPalette.SaffronGold.copy(alpha = 0.85f),
                            )
                        ),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_parseh_splash),
                    contentDescription = "Parseh",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                )
            }

            Spacer(Modifier.height(28.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.alpha(textAlpha.value),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "پـرسـه",
                        color = HarmonyPalette.PearlText,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(HarmonyPalette.Turquoise.copy(alpha = 0.16f))
                            .border(0.8.dp, HarmonyPalette.Turquoise.copy(alpha = 0.50f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "OS 4.1",
                            color = HarmonyPalette.Turquoise,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "PARSEH • FREEDOM WITHOUT BORDERS",
                    color = HarmonyPalette.SaffronGold.copy(alpha = 0.88f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.6.sp,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "آزادی بی‌مرز در شبکه، چندپله، DNS هوشمند و سپر پیش‌فرض ضدتحریم",
                    color = HarmonyPalette.MutedText,
                    fontSize = 13.sp,
                    lineHeight = 22.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
