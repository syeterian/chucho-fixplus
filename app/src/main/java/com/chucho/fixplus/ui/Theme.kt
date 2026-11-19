package com.chucho.fixplus.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object Palette {
    val Bg = Color(0xFF0F0E13)
    val Surface = Color(0xFF19171F)
    val Surface2 = Color(0xFF24212C)
    val Line = Color(0xFF2F2B38)
    val Text = Color(0xFFF4F1F8)
    val Muted = Color(0xFF9C96A8)
    val Peach = Color(0xFFFF9A6B)
    val Pink = Color(0xFFFF4F8B)
    val Violet = Color(0xFF7B5CFF)
    val Accent = Pink
    val gradient = Brush.linearGradient(listOf(Peach, Pink, Violet))
}

@Composable
fun ChuchoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.Pink,
            onPrimary = Color.White,
            secondary = Palette.Violet,
            background = Palette.Bg,
            onBackground = Palette.Text,
            surface = Palette.Surface,
            onSurface = Palette.Text,
            surfaceVariant = Palette.Surface2,
            onSurfaceVariant = Palette.Muted,
            outline = Palette.Line,
        ),
        content = content,
    )
}
