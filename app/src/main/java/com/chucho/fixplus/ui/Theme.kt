package com.chucho.fixplus.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.chucho.fixplus.R

/** "Quiet luxury" palette: warm ink, one blush accent, pearl text. No gradients in the UI. */
object Palette {
    val Ink = Color(0xFF0E0C10)       // ground
    val Velvet = Color(0xFF17151B)    // surfaces, sheets
    val Smoke = Color(0xFF24212A)     // controls, chips
    val Track = Color(0xFF36323D)     // slider tracks, dividers
    val Hairline = Color(0x12FFFFFF)  // 7% white borders
    val Pearl = Color(0xFFF5F2F7)     // text
    val Muted = Color(0xFFA39DAD)     // secondary text (7:1 on Ink)
    val Faint = Color(0xFF6E6878)     // disabled
    val Blush = Color(0xFFF5B7C5)     // the one accent
    val BlushInk = Color(0xFF1A0E13)  // text on blush
    val Rose = Color(0xFFC2566F)      // small markers on pearl

    // older names kept so nothing else breaks
    val Bg = Ink
    val Surface = Velvet
    val Surface2 = Smoke
    val Line = Track
    val Text = Pearl
    val Pink = Blush
    val Accent = Blush
}

@OptIn(ExperimentalTextApi::class)
private fun jakarta(w: Int) = Font(
    R.font.plus_jakarta_sans,
    weight = FontWeight(w),
    variationSettings = FontVariation.Settings(FontVariation.weight(w)),
)

val Jakarta = FontFamily(jakarta(300), jakarta(400), jakarta(500), jakarta(600), jakarta(700))

private fun TextStyle.j() = copy(fontFamily = Jakarta)

private val AppTypography = Typography().let { t ->
    Typography(
        displayLarge = t.displayLarge.j(), displayMedium = t.displayMedium.j(), displaySmall = t.displaySmall.j(),
        headlineLarge = t.headlineLarge.j(), headlineMedium = t.headlineMedium.j(), headlineSmall = t.headlineSmall.j(),
        titleLarge = t.titleLarge.j(), titleMedium = t.titleMedium.j(), titleSmall = t.titleSmall.j(),
        bodyLarge = t.bodyLarge.j(), bodyMedium = t.bodyMedium.j(), bodySmall = t.bodySmall.j(),
        labelLarge = t.labelLarge.j(), labelMedium = t.labelMedium.j(), labelSmall = t.labelSmall.j(),
    )
}

@Composable
fun ChuchoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.Blush,
            onPrimary = Palette.BlushInk,
            secondary = Palette.Blush,
            background = Palette.Ink,
            onBackground = Palette.Pearl,
            surface = Palette.Velvet,
            onSurface = Palette.Pearl,
            surfaceVariant = Palette.Smoke,
            onSurfaceVariant = Palette.Muted,
            outline = Palette.Track,
        ),
        typography = AppTypography,
        content = content,
    )
}
