package com.deutsch.vocab.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Ink & Mist: cool mist ground + ink teal primary + amber for "learning". */
object AppColors {
    val Ink = Color(0xFF1A1F2C)
    val InkMuted = Color(0xFF6B7585)
    val MistTop = Color(0xFFE8ECF1)
    val MistBottom = Color(0xFFE8ECF1)
    val Surface = Color(0xFFFFFFFF)
    val SurfaceBorder = Color(0xFFE2E6EC)
    /** Learning / secondary accent (琥珀). */
    val Accent = Color(0xFFC48A3A)
    val AccentSoft = Color(0x33C48A3A)
    /** Primary action / mastered (墨青). */
    val Teal = Color(0xFF2A6B66)
    val TealSoft = Color(0x1F2A6B66)
    val Bar = Color(0xFF2A6B66)
    val BarGhost = Color(0x1A1A1F2C)
    val Danger = Color(0xFFB54A3A)
}

object AppType {
    val Brand = FontFamily.SansSerif
    val Body = FontFamily.SansSerif
}

object AppShape {
    val Card = RoundedCornerShape(20.dp)
    val Pill = RoundedCornerShape(999.dp)
    val Field = RoundedCornerShape(16.dp)
    val Chip = RoundedCornerShape(14.dp)
}

@Composable
fun AppAtmosphere(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(AppColors.MistTop, AppColors.MistBottom)
                )
            )
    ) {
        content()
    }
}

fun Modifier.softCard(
    radius: Dp = 20.dp,
    elevation: Dp = 6.dp
): Modifier {
    val shape = RoundedCornerShape(radius)
    return this
        .shadow(elevation, shape, clip = false, ambientColor = Color(0x14000000), spotColor = Color(0x1A000000))
        .clip(shape)
        .background(AppColors.Surface)
        .border(1.dp, AppColors.SurfaceBorder, shape)
}
