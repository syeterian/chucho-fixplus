package com.chucho.fixplus.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.chucho.fixplus.core.Pt
import kotlin.math.min
import kotlin.math.roundToInt

/** Maps between image pixels and the canvas, including the user's pinch zoom and pan. */
class ViewMapper(val imgW: Int, val imgH: Int, val cw: Float, val ch: Float, val zoom: Float, val pan: Offset) {
    private val s0 = min(cw / imgW, ch / imgH)
    private val left0 = (cw - imgW * s0) / 2f
    private val top0 = (ch - imgH * s0) / 2f
    val scale get() = s0 * zoom

    fun toScreen(x: Float, y: Float): Offset {
        val fx = left0 + x * s0
        val fy = top0 + y * s0
        return Offset(cw / 2f + pan.x + (fx - cw / 2f) * zoom, ch / 2f + pan.y + (fy - ch / 2f) * zoom)
    }

    fun toImage(o: Offset): Pt {
        val fx = (o.x - cw / 2f - pan.x) / zoom + cw / 2f
        val fy = (o.y - ch / 2f - pan.y) / zoom + ch / 2f
        return Pt((fx - left0) / s0, (fy - top0) / s0)
    }
}

/**
 * Shows a bitmap fitted to the area. Two fingers always zoom and pan. One finger is sent to
 * [onTouch] (in image pixels) when [touchEnabled], otherwise it pans the zoomed photo.
 */
@Composable
fun ImageCanvas(
    bitmap: Bitmap,
    touchEnabled: Boolean,
    onTouch: (kind: Int, p: Pt) -> Unit,
    modifier: Modifier = Modifier,
    overlay: DrawScope.(ViewMapper) -> Unit = {},
    onHold: (Boolean) -> Unit = {},
) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val bw = bitmap.width
    val bh = bitmap.height
    val touchOn by rememberUpdatedState(touchEnabled)
    val onTouchNow by rememberUpdatedState(onTouch)
    val onHoldNow by rememberUpdatedState(onHold)
    val dims by rememberUpdatedState(bw to bh)

    Canvas(
        modifier = modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val cw = this.size.width.toFloat(); val ch = this.size.height.toFloat()
                fun mapper() = ViewMapper(dims.first, dims.second, cw, ch, zoom, pan)
                var brushing = touchOn
                var multi = false
                if (brushing) onTouchNow(0, mapper().toImage(down.position))
                down.consume()
                if (!brushing) {
                    // Hold still for a moment = show the "before" photo until the finger lifts.
                    val quick: Boolean? = withTimeoutOrNull(260L) {
                        var r: Boolean? = null
                        while (r == null) {
                            val ev = awaitPointerEvent()
                            val pr = ev.changes.filter { it.pressed }
                            r = when {
                                pr.isEmpty() -> true
                                pr.size >= 2 -> false
                                (pr[0].position - down.position).getDistance() > 24f -> false
                                else -> null
                            }
                        }
                        r
                    }
                    if (quick == null) {
                        onHoldNow(true)
                        while (true) {
                            val ev = awaitPointerEvent()
                            ev.changes.forEach { it.consume() }
                            if (ev.changes.none { it.pressed }) break
                        }
                        onHoldNow(false)
                        return@awaitEachGesture
                    }
                    if (quick == true) return@awaitEachGesture
                }
                while (true) {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) break
                    if (pressed.size >= 2) {
                        if (brushing) { onTouchNow(2, mapper().toImage(pressed[0].position)); brushing = false }
                        multi = true
                        val z = event.calculateZoom()
                        val p = event.calculatePan()
                        val c = event.calculateCentroid(useCurrent = true)
                        val newZoom = (zoom * z).coerceIn(1f, 8f)
                        // keep the point under the fingers fixed
                        val center = Offset(cw / 2f, ch / 2f)
                        val anchor = (c - center - pan) / zoom
                        pan = c - center - anchor * newZoom + p
                        zoom = newZoom
                        if (zoom <= 1.001f) pan = Offset.Zero
                    } else if (!multi) {
                        val ch0 = pressed[0]
                        if (brushing) onTouchNow(1, mapper().toImage(ch0.position))
                        else if (zoom > 1f) pan += ch0.positionChange()
                    }
                    event.changes.forEach { it.consume() }
                }
                if (brushing) onTouchNow(2, mapper().toImage(down.position))
            }
        }
    ) {
        val m = ViewMapper(bw, bh, this.size.width, this.size.height, zoom, pan)
        val tl = m.toScreen(0f, 0f)
        val br = m.toScreen(bw.toFloat(), bh.toFloat())
        drawImage(
            image = image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(bw, bh),
            dstOffset = IntOffset(tl.x.roundToInt(), tl.y.roundToInt()),
            dstSize = IntSize((br.x - tl.x).roundToInt().coerceAtLeast(1), (br.y - tl.y).roundToInt().coerceAtLeast(1)),
            filterQuality = FilterQuality.High,
        )
        overlay(m)
    }
}
