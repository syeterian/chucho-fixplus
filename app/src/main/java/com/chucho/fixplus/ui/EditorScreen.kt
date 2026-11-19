package com.chucho.fixplus.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoFilter
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chucho.fixplus.core.BgMode
import com.chucho.fixplus.core.BodyKnob
import com.chucho.fixplus.core.Effect
import com.chucho.fixplus.core.FaceKnob
import com.chucho.fixplus.core.Filters
import com.chucho.fixplus.editor.AdjustKnob
import com.chucho.fixplus.editor.AdjustSession
import com.chucho.fixplus.editor.AutoSession
import com.chucho.fixplus.editor.BackgroundSession
import com.chucho.fixplus.editor.BodySession
import com.chucho.fixplus.editor.CropSession
import com.chucho.fixplus.editor.EditorViewModel
import com.chucho.fixplus.editor.EffectsSession
import com.chucho.fixplus.editor.FaceSession
import com.chucho.fixplus.editor.FilterSession
import com.chucho.fixplus.editor.MakeupPart
import com.chucho.fixplus.editor.MakeupSession
import com.chucho.fixplus.editor.RecolorSession
import com.chucho.fixplus.editor.ReshapeMode
import com.chucho.fixplus.editor.ReshapeSession
import com.chucho.fixplus.editor.RetouchMode
import com.chucho.fixplus.editor.RetouchSession
import com.chucho.fixplus.editor.Session
import com.chucho.fixplus.editor.StretchSession
import com.chucho.fixplus.editor.TextSession
import com.chucho.fixplus.editor.ToolId
import com.chucho.fixplus.editor.TouchEv
import com.chucho.fixplus.editor.TouchKind
import kotlinx.coroutines.delay

private val toolIcons: Map<ToolId, ImageVector> = mapOf(
    ToolId.AUTO to Icons.Filled.AutoAwesome,
    ToolId.FACE to Icons.Filled.Face,
    ToolId.BODY to Icons.Filled.AccessibilityNew,
    ToolId.RESHAPE to Icons.Filled.Gesture,
    ToolId.STRETCH to Icons.Filled.Height,
    ToolId.RETOUCH to Icons.Filled.Healing,
    ToolId.MAKEUP to Icons.Filled.Palette,
    ToolId.RECOLOR to Icons.Filled.FormatColorFill,
    ToolId.BACKGROUND to Icons.Filled.Wallpaper,
    ToolId.EFFECTS to Icons.Filled.AutoFixHigh,
    ToolId.FILTERS to Icons.Filled.PhotoFilter,
    ToolId.ADJUST to Icons.Filled.Tune,
    ToolId.TEXT to Icons.Filled.TextFields,
    ToolId.CROP to Icons.Filled.Crop,
)

@Composable
fun EditorScreen(vm: EditorViewModel, onExit: () -> Unit) {
    var comparing by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }
    val toolScroll = rememberScrollState()
    val session = vm.session

    BackHandler {
        when {
            session != null -> vm.cancel()
            vm.edited -> confirmExit = true
            else -> onExit()
        }
    }

    Column(Modifier.fillMaxSize().background(Palette.Bg).statusBarsPadding().navigationBarsPadding()) {
        // ---- top bar
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (session != null) vm.cancel() else if (vm.edited) confirmExit = true else onExit() }) {
                Icon(Icons.Filled.Close, "Close", tint = Palette.Text)
            }
            val undoOn = if (session != null) vm.canStepUndo else vm.canUndo
            val redoOn = if (session != null) vm.canStepRedo else vm.canRedo
            IconButton(onClick = { if (session != null) vm.undoStep() else vm.undo() }, enabled = undoOn) {
                Icon(Icons.AutoMirrored.Filled.Undo, "Undo", tint = if (undoOn) Palette.Text else Palette.Line)
            }
            IconButton(onClick = { if (session != null) vm.redoStep() else vm.redo() }, enabled = redoOn) {
                Icon(Icons.AutoMirrored.Filled.Redo, "Redo", tint = if (redoOn) Palette.Text else Palette.Line)
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).pointerInput(Unit) {
                    detectTapGestures(onPress = { comparing = true; tryAwaitRelease(); comparing = false })
                },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Compare, "Hold to compare", tint = if (comparing) Palette.Pink else Palette.Text) }
            IconButton(onClick = vm::share, enabled = session == null) { Icon(Icons.Filled.Share, "Share", tint = Palette.Text) }
            Spacer(Modifier.width(4.dp))
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(Palette.gradient)
                    .clickable(enabled = session == null) { vm.save() }
                    .padding(horizontal = 18.dp, vertical = 9.dp)
            ) { Text("Save", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
            Spacer(Modifier.width(8.dp))
        }

        // ---- photo
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val bmp = if (comparing) vm.beforeBitmap else vm.display
            if (bmp != null) {
                val tick = vm.tick
                ImageCanvas(
                    bitmap = bmp,
                    touchEnabled = !comparing && session?.acceptsTouch == true,
                    onTouch = { k, p ->
                        vm.touch(TouchEv(when (k) { 0 -> TouchKind.DOWN; 1 -> TouchKind.MOVE; else -> TouchKind.UP }, p.x, p.y))
                    },
                    modifier = Modifier.fillMaxSize(),
                    onHold = { comparing = it },
                    overlay = { m ->
                        if (comparing || tick < 0) return@ImageCanvas
                        when (val s = session) {
                            is StretchSession -> {
                                val w = bmp.width.toFloat()
                                for (y in listOf(s.topShown, s.bottomShown)) {
                                    val a = m.toScreen(0f, y); val b = m.toScreen(w, y)
                                    drawLine(Palette.Pink, a, b, strokeWidth = 3.dp.toPx())
                                    drawCircle(Color.White, 9.dp.toPx(), Offset((a.x + b.x) / 2f, a.y))
                                    drawCircle(Palette.Pink, 6.dp.toPx(), Offset((a.x + b.x) / 2f, a.y))
                                }
                                val t = m.toScreen(0f, s.topShown); val b = m.toScreen(w, s.bottomShown)
                                drawRect(Palette.Pink.copy(alpha = 0.10f), t, Size(b.x - t.x, b.y - t.y))
                            }
                            is CropSession -> {
                                val r = s.rect()
                                val tl = m.toScreen(r[0], r[1]); val br = m.toScreen(r[0] + r[2], r[1] + r[3])
                                val full0 = m.toScreen(0f, 0f); val full1 = m.toScreen(bmp.width.toFloat(), bmp.height.toFloat())
                                val dim = Color(0xAA000000)
                                drawRect(dim, full0, Size(full1.x - full0.x, tl.y - full0.y))
                                drawRect(dim, Offset(full0.x, br.y), Size(full1.x - full0.x, full1.y - br.y))
                                drawRect(dim, Offset(full0.x, tl.y), Size(tl.x - full0.x, br.y - tl.y))
                                drawRect(dim, Offset(br.x, tl.y), Size(full1.x - br.x, br.y - tl.y))
                                drawRect(Color.White, tl, Size(br.x - tl.x, br.y - tl.y), style = Stroke(2.dp.toPx()))
                                for (k in 1..2) {
                                    val x = tl.x + (br.x - tl.x) * k / 3f; val y = tl.y + (br.y - tl.y) * k / 3f
                                    drawLine(Color(0x66FFFFFF), Offset(x, tl.y), Offset(x, br.y), 1.dp.toPx())
                                    drawLine(Color(0x66FFFFFF), Offset(tl.x, y), Offset(br.x, y), 1.dp.toPx())
                                }
                            }
                            else -> {}
                        }
                        val p = vm.brush
                        val s = session
                        if (p != null && s != null && s.cursorRadius > 0f) {
                            val c = m.toScreen(p.x, p.y)
                            drawCircle(Color.White, s.cursorRadius * m.scale, c, style = Stroke(1.5.dp.toPx()))
                            drawCircle(Color(0x55000000), s.cursorRadius * m.scale + 1.5.dp.toPx(), c, style = Stroke(1.dp.toPx()))
                        }
                    },
                )
            }
            if (comparing) {
                Text(
                    if (session != null) "Before this tool" else "Before", color = Color.White, fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.TopCenter).padding(10.dp).clip(RoundedCornerShape(50))
                        .background(Color(0x99000000)).padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
            vm.busy?.let { label ->
                Column(
                    Modifier.clip(RoundedCornerShape(18.dp)).background(Color(0xE6141218)).padding(horizontal = 24.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(color = Palette.Pink, strokeWidth = 3.dp, modifier = Modifier.size(30.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(label, color = Palette.Text, fontSize = 13.sp)
                }
            }
            vm.message?.let { msg ->
                LaunchedEffect(msg) { delay(3500); if (vm.message == msg) vm.message = null }
                Text(
                    msg, color = Palette.Text, fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp).clip(RoundedCornerShape(14.dp))
                        .background(Palette.Surface2).clickable { vm.message = null }.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        }

        // ---- bottom
        Column(Modifier.fillMaxWidth().background(Palette.Surface)) {
            if (session == null) {
                Text(
                    "Tip: press and hold the photo to see the before",
                    color = Palette.Muted, fontSize = 11.sp,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(toolScroll).padding(horizontal = 6.dp, vertical = 8.dp),
                ) {
                    for (t in ToolId.entries) ToolButton(toolIcons.getValue(t), t.label) { vm.startTool(t) }
                }
            } else {
                Spacer(Modifier.height(6.dp))
                androidx.compose.runtime.CompositionLocalProvider(LocalCheckpoint provides vm::checkpoint) {
                    ToolPanel(vm, session)
                }
                Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = vm::cancel) { Icon(Icons.Filled.Close, "Cancel", tint = Palette.Text) }
                    Spacer(Modifier.weight(1f))
                    Text(session.tool.label, color = Palette.Text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = vm::apply) { Icon(Icons.Filled.Check, "Apply", tint = Palette.Pink) }
                }
            }
        }
    }

    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("Leave without saving?") },
            text = { Text("Your edits on this photo will be lost.") },
            confirmButton = { TextButton(onClick = { confirmExit = false; vm.save { onExit() } }) { Text("Save & close") } },
            dismissButton = { TextButton(onClick = { confirmExit = false; onExit() }) { Text("Discard", color = Palette.Muted) } },
            containerColor = Palette.Surface2,
        )
    }
}

@Composable
private fun ToolPanel(vm: EditorViewModel, session: Session) {
    val re = vm::rerender
    when (val s = session) {
        is AutoSession -> {
            Hint("One tap: smoother skin, slimmer face, brighter eyes and teeth.")
            ValueSlider("Beautify", s.amount, false, { s.amount = it; re() })
        }
        is FaceSession -> {
            if (s.face == null) Hint("No face found in this photo.")
            PillRow { for (k in FaceKnob.entries) Pill(k.label, s.selected == k, { s.selected = k }, dot = (s.values[k] ?: 0f) != 0f) }
            ValueSlider(s.selected.label, s.values[s.selected] ?: 0f, true, { s.values[s.selected] = it; re() })
        }
        is BodySession -> {
            if (s.pose == null) Hint("No body found — try a photo showing shoulders and hips.")
            PillRow { for (k in BodyKnob.entries) Pill(k.label, s.selected == k, { s.selected = k }, dot = (s.values[k] ?: 0f) != 0f) }
            ValueSlider(s.selected.label, s.values[s.selected] ?: 0f, true, { s.values[s.selected] = it; re() })
        }
        is ReshapeSession -> {
            PillRow {
                for (m in ReshapeMode.entries) Pill(m.label, s.mode == m, { s.mode = m })
                Pill("Reset", false, { s.reset(); re() })
            }
            ValueSlider("Brush size", s.size, false, { s.size = it })
            ValueSlider("Strength", s.strength, false, { s.strength = it })
            Hint("Drag on the photo. Two fingers to zoom.")
        }
        is StretchSession -> {
            Hint("Drag the two lines around the legs or body, then stretch.")
            ValueSlider("Stretch", s.amount / 0.5f, true, { s.amount = if (it >= 0) it * 0.5f else it * 0.3f; re() })
        }
        is RetouchSession -> {
            PillRow { for (m in RetouchMode.entries) Pill(m.label, s.mode == m, { s.mode = m }) }
            when (s.mode) {
                RetouchMode.SMOOTH -> {
                    ValueSlider("Auto smooth", s.smoothAmount, false, { s.smoothAmount = it; re() })
                    BrushRow(s.size, { s.size = it }, s.erase, { s.erase = it }, "Or paint extra smoothing")
                }
                RetouchMode.HEAL -> {
                    ValueSlider("Spot size", s.size, false, { s.size = it })
                    Hint("Tap each spot or blemish to remove it.")
                }
                RetouchMode.TEETH -> {
                    if (s.hasFace) PillRow { Pill("Auto whiten", false, { s.requestAutoTeeth(); re() }) }
                    BrushRow(s.size, { s.size = it }, s.erase, { s.erase = it }, "Paint over the teeth")
                }
                RetouchMode.EYEBAGS -> BrushRow(s.size, { s.size = it }, s.erase, { s.erase = it }, "Paint under the eyes")
                RetouchMode.TONE -> ValueSlider("Fair ← → Tan", s.tone, true, { s.tone = it; re() })
            }
        }
        is MakeupSession -> {
            if (s.face == null) Hint("No face found in this photo.")
            PillRow { for (p in MakeupPart.entries) Pill(p.label, s.selected == p, { s.selected = p }, dot = (s.amounts[p] ?: 0f) > 0f) }
            SwatchRow(s.colors[s.selected] ?: s.selected.defaultColor, {
                s.colors[s.selected] = it
                if ((s.amounts[s.selected] ?: 0f) == 0f) s.amounts[s.selected] = 0.6f
                re()
            })
            ValueSlider("Intensity", s.amounts[s.selected] ?: 0f, false, { s.amounts[s.selected] = it; re() })
        }
        is RecolorSession -> {
            Hint("Paint over hair, eyes, nails or clothes to change their colour.")
            SwatchRow(s.color, { s.color = it; re() })
            ValueSlider("Strength", s.amount, false, { s.amount = it; re() })
            BrushRow(s.size, { s.size = it }, s.erase, { s.erase = it }, null)
        }
        is BackgroundSession -> {
            if (s.person == null) Hint("Couldn't find the person in this photo.")
            PillRow { for (m in BgMode.entries) Pill(m.label, s.mode == m, { s.mode = m; re() }) }
            if (s.mode == BgMode.COLOR || s.mode == BgMode.GRADIENT) SwatchRow(s.color, { s.color = it; re() })
            ValueSlider("Strength", s.amount, false, { s.amount = it; re() })
        }
        is EffectsSession -> {
            PillRow { for (e in Effect.entries) Pill(e.label, s.effect == e, { s.effect = e; re() }) }
            if (s.effect == Effect.LEAK || s.effect == Effect.DUOTONE) SwatchRow(s.color, { s.color = it; re() })
            ValueSlider("Amount", s.amount, false, { s.amount = it; re() })
        }
        is FilterSession -> {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Filters.all.forEachIndexed { i, f ->
                    Column(
                        Modifier.clickable { s.index = i; re() },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val thumb = vm.filterThumbs.getOrNull(i)
                        val border = if (s.index == i) Palette.Pink else Color.Transparent
                        Box(Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(Palette.Surface2).border(2.dp, border, RoundedCornerShape(12.dp))) {
                            if (thumb != null) Image(thumb.asImageBitmap(), f.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(f.name, fontSize = 11.sp, color = if (s.index == i) Palette.Text else Palette.Muted)
                    }
                }
            }
            if (s.index != 0) ValueSlider("Intensity", s.amount, false, { s.amount = it; re() })
        }
        is AdjustSession -> {
            PillRow { for (k in AdjustKnob.entries) Pill(k.label, s.selected == k, { s.selected = k }, dot = k.get(s.params) != 0f) }
            ValueSlider(s.selected.label, s.selected.get(s.params), s.selected.bipolar, { s.params = s.selected.set(s.params, it); re() })
        }
        is TextSession -> {
            OutlinedTextField(
                value = s.text, onValueChange = { s.text = it; re() },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                singleLine = false, maxLines = 3,
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Palette.Pink, unfocusedBorderColor = Palette.Line, focusedTextColor = Palette.Text, unfocusedTextColor = Palette.Text),
            )
            SwatchRow(s.color, { s.color = it; re() })
            PillRow {
                Pill("Bold", s.bold, { s.bold = !s.bold; re() })
                Pill("Shadow", s.shadow, { s.shadow = !s.shadow; re() })
            }
            ValueSlider("Size", s.size, false, { s.size = it; re() })
            Hint("Drag on the photo to move the text.")
        }
        is CropSession -> {
            PillRow {
                Pill("Rotate", false, { s.rotate(); re() })
                Pill("Flip", false, { s.flip(); re() })
                for ((name, a) in listOf("Original" to 0f, "1:1" to 1f, "4:5" to 0.8f, "3:4" to 0.75f, "9:16" to 9f / 16f, "16:9" to 16f / 9f)) {
                    Pill(name, s.aspect == a, { s.aspect = a; re() })
                }
            }
            ValueSlider("Size", s.zoom, false, { s.zoom = it.coerceAtLeast(0.2f); re() })
            Hint("Drag on the photo to move the crop.")
        }
    }
}

@Composable
private fun BrushRow(size: Float, onSize: (Float) -> Unit, erase: Boolean, onErase: (Boolean) -> Unit, hint: String?) {
    PillRow {
        Pill("Paint", !erase, { onErase(false) })
        Pill("Erase", erase, { onErase(true) })
        if (hint != null) Text(hint, color = Palette.Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp))
    }
    ValueSlider("Brush size", size, false, onSize)
}

@Composable
private fun Hint(text: String) {
    Text(text, color = Palette.Muted, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp))
}
