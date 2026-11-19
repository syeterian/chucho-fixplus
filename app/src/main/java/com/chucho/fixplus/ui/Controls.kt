package com.chucho.fixplus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** Called after a finished change (slider released, pill or colour tapped) to record an undo step. */
val LocalCheckpoint = staticCompositionLocalOf<() -> Unit> { {} }

/** Slider with a label and a live value. Bipolar sliders run -100..100 with the thumb starting centred. */
@Composable
fun ValueSlider(label: String, value: Float, bipolar: Boolean, onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    val checkpoint = LocalCheckpoint.current
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Palette.Muted, fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            val shown = (value * 100).roundToInt()
            Text(if (bipolar && shown > 0) "+$shown" else "$shown", color = Palette.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onChange(0f); checkpoint() }.padding(horizontal = 6.dp, vertical = 2.dp))
        }
        Slider(
            value = value,
            onValueChange = { v -> onChange(if (bipolar && kotlin.math.abs(v) < 0.05f) 0f else v) },
            onValueChangeFinished = checkpoint,
            valueRange = if (bipolar) -1f..1f else 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Palette.Pink,
                inactiveTrackColor = Palette.Line,
            ),
            modifier = Modifier.height(36.dp),
        )
    }
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit, dot: Boolean = false) {
    val checkpoint = LocalCheckpoint.current
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Palette.Text else Palette.Surface2)
            .clickable { onClick(); checkpoint() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text, color = if (selected) Palette.Bg else Palette.Text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            if (dot) {
                Spacer(Modifier.width(6.dp))
                Box(Modifier.size(5.dp).clip(CircleShape).background(Palette.Pink))
            }
        }
    }
}

@Composable
fun PillRow(content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

val Swatches = listOf(
    0xFFFFFFFF, 0xFF141218, 0xFFC2185B, 0xFFE53950, 0xFFFF7A8A, 0xFFB5545C, 0xFF8E3B2E, 0xFF5D3A1A, 0xFFD4A15A, 0xFFE8C07D,
    0xFFFFD6E0, 0xFFCDB4FF, 0xFF8E5BA8, 0xFF7B5CFF, 0xFF3F7DFF, 0xFF4FC3F7, 0xFF2E7D6B, 0xFF7FD1AE, 0xFFFF9A6B, 0xFFFFE082,
).map { it.toInt() }

@Composable
fun SwatchRow(selected: Int, onPick: (Int) -> Unit, colors: List<Int> = Swatches) {
    val checkpoint = LocalCheckpoint.current
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        for (c in colors) {
            val sel = c == selected
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(c))
                    .border(if (sel) 2.dp else 1.dp, if (sel) Palette.Pink else Color(0x33FFFFFF), CircleShape)
                    .clickable { onPick(c); checkpoint() }
            )
        }
    }
}

@Composable
fun ToolButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Palette.Surface2),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = label, tint = Palette.Text, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.height(6.dp))
        Text(label, color = Palette.Muted, fontSize = 11.sp)
    }
}
