package com.chucho.fixplus.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

/** Called after a finished change (slider released, pill or colour tapped) to record an undo step. */
val LocalCheckpoint = staticCompositionLocalOf<() -> Unit> { {} }

// ------------------------------------------------------------------ brand

/** Logo A: an open blush "C" with a four-point spark, optionally on its velvet tile. */
@Composable
fun LogoMark(size: Int, tile: Boolean = true, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size.dp)) {
        val s = this.size.width / 100f
        if (tile) drawRoundRect(Palette.Velvet, cornerRadius = CornerRadius(23 * s, 23 * s))
        drawArc(
            color = Palette.Blush, startAngle = 30f, sweepAngle = 290f, useCenter = false,
            topLeft = Offset((46 - 26) * s, (52 - 26) * s), size = Size(52 * s, 52 * s),
            style = Stroke(width = (if (size < 40) 11 else 10) * s, cap = StrokeCap.Round),
        )
        val p = Path().apply {
            moveTo(80 * s, 15 * s)
            cubicTo(81.2f * s, 22.8f * s, 84.2f * s, 24.6f * s, 91 * s, 26 * s)
            cubicTo(84.2f * s, 27.4f * s, 81.2f * s, 29.2f * s, 80 * s, 37 * s)
            cubicTo(78.8f * s, 29.2f * s, 75.8f * s, 27.4f * s, 69 * s, 26 * s)
            cubicTo(75.8f * s, 24.6f * s, 78.8f * s, 22.8f * s, 80 * s, 15 * s)
            close()
        }
        drawPath(p, Palette.Pearl)
    }
}

@Composable
fun Wordmark(fontSize: TextUnit) {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append("chucho ") }
            withStyle(SpanStyle(fontWeight = FontWeight.Light)) { append("fix") }
            withStyle(SpanStyle(fontWeight = FontWeight.Medium, color = Palette.Blush)) { append("+") }
        },
        color = Palette.Pearl, fontSize = fontSize, letterSpacing = (-0.02f * fontSize.value).sp,
    )
}

// ------------------------------------------------------------------ slider

/**
 * Precise slider: hairline track, blush fill from the centre (bipolar) or the start, a centre tick,
 * pearl thumb with a soft halo. Snaps to 0 near the centre; tapping the value resets it.
 */
@Composable
fun ValueSlider(label: String, value: Float, bipolar: Boolean, onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    val checkpoint = LocalCheckpoint.current
    val change by rememberUpdatedState(onChange)
    val min = if (bipolar) -1f else 0f
    fun snap(v: Float) = v.coerceIn(min, 1f).let { if (bipolar && abs(it) < 0.05f) 0f else it }

    Column(modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Palette.Muted, fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            val shown = (value * 100).roundToInt()
            Text(
                if (bipolar && shown > 0) "+$shown" else "$shown",
                color = Palette.Pearl, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { change(0f); checkpoint() }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Canvas(
            Modifier.fillMaxWidth().height(40.dp)
                .semantics {
                    contentDescription = label
                    progressBarRangeInfo = ProgressBarRangeInfo(value, min..1f)
                    setProgress { v -> change(snap(v)); checkpoint(); true }
                }
                .pointerInput(bipolar) {
                    val pad = 12.dp.toPx()
                    fun toValue(x: Float) = snap(min + ((x - pad) / (size.width - 2 * pad)) * (1f - min))
                    detectTapGestures(onTap = { o -> change(toValue(o.x)); checkpoint() })
                }
                .pointerInput(bipolar) {
                    val pad = 12.dp.toPx()
                    fun toValue(x: Float) = snap(min + ((x - pad) / (size.width - 2 * pad)) * (1f - min))
                    detectHorizontalDragGestures(
                        onDragStart = { o -> change(toValue(o.x)) },
                        onDragEnd = { checkpoint() },
                        onDragCancel = { checkpoint() },
                        onHorizontalDrag = { ch, _ -> change(toValue(ch.position.x)) },
                    )
                }
        ) {
            val pad = 12.dp.toPx()
            val w = size.width - 2 * pad
            val cy = size.height / 2f
            fun xOf(v: Float) = pad + (v - min) / (1f - min) * w
            drawLine(Palette.Track, Offset(pad, cy), Offset(pad + w, cy), 2.dp.toPx(), cap = StrokeCap.Round)
            val from = if (bipolar) xOf(0f) else xOf(min)
            val to = xOf(value)
            if (abs(to - from) > 0.5f) drawLine(Palette.Blush, Offset(from, cy), Offset(to, cy), 4.dp.toPx(), cap = StrokeCap.Round)
            if (bipolar) drawLine(Palette.Faint, Offset(xOf(0f), cy - 8.dp.toPx()), Offset(xOf(0f), cy + 8.dp.toPx()), 2.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(Palette.Blush.copy(alpha = 0.16f), 18.dp.toPx(), Offset(to, cy))
            drawCircle(Palette.Pearl, 12.dp.toPx(), Offset(to, cy))
        }
    }
}

// ------------------------------------------------------------------ chips, swatches, buttons

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit, dot: Boolean = false) {
    val checkpoint = LocalCheckpoint.current
    Box(
        Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) Palette.Pearl else Palette.Smoke)
            .clickable { onClick(); checkpoint() }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text, color = if (selected) Palette.Ink else Palette.Pearl, fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            )
            if (dot) {
                Spacer(Modifier.width(6.dp))
                Box(Modifier.size(5.dp).clip(CircleShape).background(if (selected) Palette.Rose else Palette.Blush))
            }
        }
    }
}

@Composable
fun PillRow(content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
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
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (c in colors) {
            val sel = c == selected
            Box(
                Modifier
                    .size(if (sel) 36.dp else 32.dp)
                    .clip(CircleShape)
                    .border(2.dp, if (sel) Palette.Pearl else Color.Transparent, CircleShape)
                    .padding(if (sel) 4.dp else 0.dp)
                    .clip(CircleShape)
                    .background(Color(c))
                    .border(1.dp, Palette.Hairline, CircleShape)
                    .clickable { onPick(c); checkpoint() }
            )
        }
    }
}

/** Tool shortcut in the editor's tool rail. */
@Composable
fun ToolButton(icon: ImageVector, label: String, accent: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier.width(68.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(52.dp).clip(RoundedCornerShape(18.dp)).background(Palette.Velvet)
                .border(1.dp, Palette.Hairline, RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = if (accent) Palette.Blush else Palette.Pearl, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.height(8.dp))
        Text(label, color = Palette.Pearl, fontSize = 12.sp)
    }
}

@Composable
fun Hint(text: String) {
    Text(text, color = Palette.Muted, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 2.dp))
}
