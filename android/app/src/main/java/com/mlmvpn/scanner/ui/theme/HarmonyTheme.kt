package com.mlmvpn.scanner.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Authentic Huawei HarmonyOS NEXT frosted-glass design tokens for Parseh v4.1.1.
 *
 * Palette derived directly from the HarmonyOS luminous azure/cyan/emerald aesthetic:
 * - Bright sapphire-aqua-emerald translucent backdrop (never flat black)
 * - Crisp frosted pearl glass cards with white specular top-lit hairlines
 * - Signature Huawei Cobalt (#0A59F7), Electric Cyan (#00E5FF), & Active Orange (#FF6A00)
 * - Spring magnification on touch/selection (Apple/HarmonyOS zoom feel)
 */
object HarmonyPalette {
    val CanvasTop = Color(0xFF0A4DA2)
    val CanvasMid = Color(0xFF0F88B8)
    val CanvasLow = Color(0xFF0B9F8E)
    val CanvasBot = Color(0xFF09427C)

    // Luminous frosted glass fills over the vivid HarmonyOS wallpaper
    val CardSurfaceTop = Color.White.copy(alpha = 0.24f)
    val CardSurfaceBot = Color.White.copy(alpha = 0.13f)
    val CardBorderLit = Color.White.copy(alpha = 0.48f)
    val CardBorderDim = Color.White.copy(alpha = 0.16f)

    // Active / energized HarmonyOS tones
    val Turquoise = Color(0xFF00F0FF)
    val TurquoiseDeep = Color(0xFF00B4D8)
    val HarmonyBlue = Color(0xFF0A59F7)
    val HarmonySky = Color(0xFF38BDF8)
    val HarmonyOrange = Color(0xFFFF6A00)
    val SaffronGold = Color(0xFFFFB020)
    val RoseCoral = Color(0xFFFF4D7E)
    val Emerald = Color(0xFF22E58B)
    val Amethyst = Color(0xFF9B6BFF)

    val PearlText = Color(0xFFFFFFFF)
    val MutedText = Color(0xFFE6F3FF).copy(alpha = 0.84f)
    val DimText = Color(0xFFD0E8FF).copy(alpha = 0.68f)

    val CanvasBrush = Brush.verticalGradient(listOf(CanvasTop, CanvasMid, CanvasLow, CanvasBot))
    val ShadeBrush = Brush.verticalGradient(
        listOf(
            Color(0xFF0C58B8).copy(alpha = 0.90f),
            Color(0xFF0B80AD).copy(alpha = 0.86f),
            Color(0xFF084B84).copy(alpha = 0.92f),
        )
    )
    val CardSurfaceBrush = Brush.verticalGradient(listOf(CardSurfaceTop, CardSurfaceBot))
    val CardBorderBrush = Brush.linearGradient(listOf(CardBorderLit, CardBorderDim))
    val ActiveBorderBrush = Brush.linearGradient(
        listOf(Turquoise.copy(alpha = 0.95f), Color.White.copy(alpha = 0.62f), HarmonyOrange.copy(alpha = 0.55f))
    )
    val ActiveFillBrush = Brush.linearGradient(
        listOf(
            HarmonyBlue.copy(alpha = 0.72f),
            Color(0xFF0A8FD6).copy(alpha = 0.58f),
            Color(0xFF0B629E).copy(alpha = 0.62f),
        )
    )
    val HeroAccentBrush = Brush.horizontalGradient(listOf(Turquoise, HarmonyBlue))
    val DockBrush = Brush.horizontalGradient(
        listOf(
            Color.White.copy(alpha = 0.28f),
            Color(0xFFDFF4FF).copy(alpha = 0.20f),
            Color.White.copy(alpha = 0.26f),
        )
    )
}

/**
 * Apple / HarmonyOS spring zoom feel on touch: swells cleanly upward on press, then springs back.
 */
fun Modifier.harmonyPressZoom(
    interactionSource: MutableInteractionSource? = null,
    targetScale: Float = 1.09f,
): Modifier = composed {
    val src = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) targetScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.56f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "harmony_zoom",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun HarmonyServiceCard(
    modifier: Modifier = Modifier,
    active: Boolean = false,
    cornerRadius: Dp = 26.dp,
    padding: Dp = 15.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val interaction = remember { MutableInteractionSource() }
    val baseMod = modifier
        .let { if (onClick != null) it.harmonyPressZoom(interaction, 1.035f) else it }
        .shadow(
            elevation = if (active) 12.dp else 6.dp,
            shape = shape,
            ambientColor = if (active) HarmonyPalette.Turquoise.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.16f),
            spotColor = if (active) HarmonyPalette.HarmonyBlue.copy(alpha = 0.42f) else Color.Black.copy(alpha = 0.18f),
            clip = false,
        )
        .clip(shape)
        .background(if (active) HarmonyPalette.ActiveFillBrush else HarmonyPalette.CardSurfaceBrush)
        .border(
            width = if (active) 1.35.dp else 1.0.dp,
            brush = if (active) HarmonyPalette.ActiveBorderBrush else HarmonyPalette.CardBorderBrush,
            shape = shape,
        )
        .let {
            if (onClick != null) {
                it.clickable(interactionSource = interaction, indication = null, onClick = onClick)
            } else {
                it
            }
        }
        .padding(padding)
    Column(modifier = baseMod, content = content)
}

@Composable
fun HarmonyPillButton(
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    selected: Boolean = false,
    accent: Color = HarmonyPalette.HarmonyBlue,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(999.dp)
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .harmonyPressZoom(interaction, 1.06f)
            .clip(shape)
            .background(
                if (selected) {
                    Brush.horizontalGradient(listOf(accent, accent.copy(alpha = 0.82f)))
                } else {
                    Brush.horizontalGradient(
                        listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.16f))
                    )
                }
            )
            .border(
                width = 0.9.dp,
                color = if (selected) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.38f),
                shape = shape,
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun HarmonyStatusBadge(
    text: String,
    color: Color = HarmonyPalette.Turquoise,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.28f))
            .border(0.8.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
            .padding(horizontal = 9.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
fun HarmonyIconOrb(
    icon: ImageVector,
    tint: Color,
    size: Dp = 44.dp,
    filled: Boolean = false,
) {
    val shape = RoundedCornerShape(size * 0.36f)
    Box(
        modifier = Modifier
            .size(size)
            .shadow(
                elevation = if (filled) 10.dp else 4.dp,
                shape = shape,
                ambientColor = tint.copy(alpha = 0.50f),
                spotColor = tint.copy(alpha = 0.65f),
                clip = false,
            )
            .clip(shape)
            .background(
                if (filled) Brush.linearGradient(listOf(tint, tint.copy(alpha = 0.72f)))
                else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.14f)))
            )
            .border(
                width = 1.0.dp,
                color = if (filled) Color.White.copy(alpha = 0.70f) else Color.White.copy(alpha = 0.42f),
                shape = shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (filled) Color.White else tint,
            modifier = Modifier.size(size * 0.50f),
        )
    }
}
