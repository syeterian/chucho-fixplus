package com.chucho.fixplus.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The app mark drawn natively: gradient rounded square, open "C" and a "+". */
@Composable
fun LogoMark(size: Int) {
    Canvas(Modifier.size(size.dp)) {
        val s = this.size.width / 1024f
        drawRoundRect(Palette.gradient, cornerRadius = androidx.compose.ui.geometry.CornerRadius(232 * s, 232 * s))
        drawArc(
            color = Color.White, startAngle = 25f, sweepAngle = 285f, useCenter = false,
            topLeft = Offset((450 - 250) * s, (545 - 250) * s), size = Size(500 * s, 500 * s),
            style = Stroke(width = 120 * s, cap = StrokeCap.Round),
        )
        drawLine(Color.White, Offset(780 * s, 200 * s), Offset(780 * s, 370 * s), 62 * s, cap = StrokeCap.Round)
        drawLine(Color.White, Offset(695 * s, 285 * s), Offset(865 * s, 285 * s), 62 * s, cap = StrokeCap.Round)
    }
}

@Composable
fun HomeScreen(busy: Boolean, onGallery: () -> Unit, onCamera: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(
            Brush.radialGradient(listOf(Color(0x33FF4F8B), Palette.Bg), center = Offset(200f, 120f), radius = 1400f)
        ).background(Color(0x00000000))
    ) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
        ) {
            Spacer(Modifier.height(48.dp))
            LogoMark(72)
            Spacer(Modifier.height(22.dp))
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("chucho ") }
                    withStyle(SpanStyle(fontWeight = FontWeight.Light)) { append("fix") }
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Palette.Pink)) { append("+") }
                },
                color = Palette.Text, fontSize = 40.sp, letterSpacing = (-1).sp,
            )
            Spacer(Modifier.height(8.dp))
            Text("Face, body & photo editor — made just for you.", color = Palette.Muted, fontSize = 15.sp)
            Spacer(Modifier.weight(1f))

            Feature("Face & body reshape", "Slim, V-line, eyes, waist, longer legs")
            Feature("Retouch & makeup", "Smooth skin, blemishes, teeth, lipstick")
            Feature("Backgrounds, effects & filters", "Blur, color pop, glow, 15 looks")
            Spacer(Modifier.height(28.dp))

            BigButton(Icons.Filled.PhotoLibrary, "Open a photo", primary = true, enabled = !busy, onClick = onGallery)
            Spacer(Modifier.height(12.dp))
            BigButton(Icons.Filled.PhotoCamera, "Take a photo", primary = false, enabled = !busy, onClick = onCamera)
            Spacer(Modifier.height(16.dp))
            Text(
                "Everything stays on this phone.", color = Palette.Muted, fontSize = 12.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
        if (busy) CircularProgressIndicator(color = Palette.Pink, modifier = Modifier.align(Alignment.Center))
    }
}

@Composable
private fun Feature(title: String, sub: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(Palette.gradient))
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, color = Palette.Muted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun BigButton(icon: ImageVector, label: String, primary: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().height(58.dp).clip(shape)
            .then(if (primary) Modifier.background(Palette.gradient) else Modifier.background(Palette.Surface2))
            .clickable(enabled = enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = Color.White)
        Spacer(Modifier.width(10.dp))
        Text(label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}
