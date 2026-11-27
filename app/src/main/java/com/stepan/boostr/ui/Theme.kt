package com.stepan.boostr.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

/** Barvy přesně podle designu v Claude Design. */
object BColors {
    val Bg = Color(0xFF0E0B16)
    val Surface = Color(0xFF17131F)
    val Border = Color(0xFF241D30)
    val Track = Color(0xFF2A2236)
    val Outline = Color(0xFF3A3248)
    val Chip = Color(0xFF221B2D)
    val NavBg = Color(0xFF15111D)
    val PowerBg = Color(0xFF1A1424)
    val Text = Color(0xFFECE6F5)
    val Soft = Color(0xFFC9C1D6)
    val Muted = Color(0xFFA99FB8)
    val Thumb = Color(0xFFF4EFFB)
    val Blue = Color(0xFF5B8CFF)
    val OnAccent = Color(0xFF12091F)
    val WarnBg = Color(0xFF2A1F14)
    val Warn = Color(0xFFFFC58A)
}

val ACCENTS: List<Pair<String, Long>> = listOf(
    "Violet" to 0xFFA56BFF,
    "Blue" to 0xFF5B8CFF,
    "Cyan" to 0xFF22D3EE,
    "Pink" to 0xFFFF5CA8,
)

/**
 * Písmo pro nadpisy. Design používá Space Grotesk (nadpisy) a Inter (text).
 * Až budeš chtít: stáhni .ttf z Google Fonts do res/font/ a dej sem
 * FontFamily(Font(R.font.space_grotesk_bold, FontWeight.Bold)).
 */
val Display: FontFamily = FontFamily.Default

@Composable
fun BoostrTheme(accent: Color, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = accent,
            onPrimary = BColors.OnAccent,
            background = BColors.Bg,
            onBackground = BColors.Text,
            surface = BColors.Surface,
            onSurface = BColors.Text,
            surfaceVariant = BColors.Chip,
            onSurfaceVariant = BColors.Muted,
            surfaceContainer = BColors.Surface,
            surfaceContainerHigh = Color(0xFF1E1828),
            outline = BColors.Outline,
        ),
        content = content,
    )
}
