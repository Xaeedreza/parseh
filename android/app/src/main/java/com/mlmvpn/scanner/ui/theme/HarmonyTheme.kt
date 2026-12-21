package com.mlmvpn.scanner.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * HarmonyOS / Huawei OS inspired Service Card design tokens for Parseh v4.0.
 *
 * Characterized by:
 * - Soft-depth translucent ceramic-glass surfaces on rich midnight-sapphire canvas
 * - Crisp top-lit hairline borders (135° light direction, matching the 2026 Liquid Glass icon)
 * - Generous squircle corners (22-26dp), calm breathing spacing, pill controls, bold hierarchy
 * - Signature Parseh accents: Royal Turquoise, Pearl Slate, and Warm Saffron Gold
 */
object HarmonyPalette {
    val CanvasTop = Color(0xFF0A1424)
    val CanvasMid = Color(0xFF0D2134)
    val CanvasBot = Color(0xFF070E1A)

    val CardSurfaceTop = Color(0xFF1A2840).copy(alpha = 0.88f)
    val CardSurfaceBot = Color(0xFF101A2C).copy(alpha = 0.92f)
    val CardBorderLit = Color.White.copy(alpha = 0.19f)
    val CardBorderDim = Color.White.copy(alpha = 0.06f)

    val Turquoise = Color(0xFF00E5D8)
    val TurquoiseDeep = Color(0xFF00A8A0)
    val HarmonyBlue = Color(0xFF0A59F7)
    val SaffronGold = Color(0xFFF5AF4B)
    val RoseCoral = Color(0xFFFF5C8A)
    val Emerald = Color(0xFF34D399)
    val Amethyst = Color(0xFFB37FEB)
    val PearlText = Color(0xFFF4F7FB)
    val MutedText = Color(0xFFA7B7CE)
    val DimText = Color(0xFF6F829E)

    val CanvasBrush = Brush.verticalGradient(listOf(CanvasTop, CanvasMid, CanvasBot))
    val CardSurfaceBrush = Brush.verticalGradient(listOf(CardSurfaceTop, CardSurfaceBot))
    val CardBorderBrush = Brush.linearGradient(listOf(CardBorderLit, CardBorderDim))
    val ActiveBorderBrush = Brush.linearGradient(listOf(Turquoise.copy(alpha = 0.88f), SaffronGold.copy(alpha = 0.45f)))
    val ActiveFillBrush = Brush.linearGradient(listOf(Color(0xFF0B464B), Color(0xFF0F263A), Color(0xFF091321)))
    val HeroAccentBrush = Brush.horizontalGradient(listOf(Turquoise, HarmonyBlue))
}

@Composable
fun HarmonyServiceCard(
    modifier: Modifier = Modifier,
    active: Boolean = false,
    cornerRadius: Dp = 24.dp,
    padding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val mod = modifier
        .clip(shape)
        .background(if (active) HarmonyPalette.ActiveFillBrush else HarmonyPalette.CardSurfaceBrush)
        .border(
            width = if (active) 1.3.dp else 0.9.dp,
            brush = if (active) HarmonyPalette.ActiveBorderBrush else HarmonyPalette.CardBorderBrush,
            shape = shape,
        )
        .let { if (onClick != null) it.clickable { onClick() } else it }
        .padding(padding)
    Column(modifier = mod, content = content)
}

@Composable
fun HarmonyPillButton(
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    selected: Boolean = false,
    accent: Color = HarmonyPalette.Turquoise,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(
                if (selected) Brush.horizontalGradient(listOf(accent, accent.copy(alpha = 0.78f)))
                else Brush.horizontalGradient(
                    listOf(Color.White.copy(alpha = 0.11f), Color.White.copy(alpha = 0.06f))
                )
            )
            .border(
                width = 0.8.dp,
                color = if (selected) accent else Color.White.copy(alpha = 0.16f),
                shape = shape,
            )
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) Color(0xFF041219) else accent,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = label,
            color = if (selected) Color(0xFF041219) else HarmonyPalette.PearlText,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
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
            .background(color.copy(alpha = 0.18f))
            .border(0.6.dp, color.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
            .padding(horizontal = 9.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            color = color,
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
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.34f))
            .background(
                if (filled) Brush.linearGradient(listOf(tint, tint.copy(alpha = 0.65f)))
                else Brush.linearGradient(listOf(tint.copy(alpha = 0.24f), tint.copy(alpha = 0.10f)))
            )
            .border(
                width = 0.8.dp,
                color = tint.copy(alpha = if (filled) 0.7f else 0.38f),
                shape = RoundedCornerShape(size * 0.34f),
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
