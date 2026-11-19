package com.chucho.fixplus.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FormatColorFill
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Healing
import androidx.compose.material.icons.outlined.Height
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoFilter
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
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
    ToolId.AUTO to Icons.Outlined.AutoAwesome,
    ToolId.FACE to Icons.Outlined.Face,
    ToolId.BODY to Icons.Outlined.AccessibilityNew,
    ToolId.RESHAPE to Icons.Outlined.Gesture,
    ToolId.STRETCH to Icons.Outlined.Height,
    ToolId.RETOUCH to Icons.Outlined.Healing,
    ToolId.MAKEUP to Icons.Outlined.Palette,
    ToolId.RECOLOR to Icons.Outlined.FormatColorFill,
    ToolId.BACKGROUND to Icons.Outlined.Wallpaper,
    ToolId.EFFECTS to Icons.Outlined.AutoFixHigh,
    ToolId.FILTERS to Icons.Outlined.PhotoFilter,
    ToolId.ADJUST to Icons.Outlined.Tune,
    ToolId.TEXT to Icons.Outlined.TextFields,
    ToolId.CROP to Icons.Outlined.Crop,
)

private enum class Group(val label: String, val tools: List<ToolId>) {
    BEAUTY("Beauty", listOf(ToolId.AUTO, ToolId.FACE, ToolId.RETOUCH, ToolId.MAKEUP, ToolId.RECOLOR)),
    BODY("Body", listOf(ToolId.BODY, ToolId.RESHAPE, ToolId.STRETCH)),
    LOOK("Look", listOf(ToolId.FILTERS, ToolId.EFFECTS, ToolId.BACKGROUND, ToolId.ADJUST)),
    EDIT("Edit", listOf(ToolId.CROP, ToolId.TEXT)),
}

@Composable
fun EditorScreen(vm: EditorViewModel, onExit: () -> Unit) {
    var comparing by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }
    var showSave by remember { mutableStateOf(false) }
    var group by rememberSaveable { mutableStateOf(Group.BEAUTY) }
    var showHint by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(5000); showHint = false }
    val session = vm.session

    BackHandler {
        when {
            showSave -> showSave = false
            session != null -> vm.cancel()
            vm.edited -> confirmExit = true
            else -> onExit()
        }
    }

    Box(Modifier.fillMaxSize().background(Palette.Ink)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // ---- top bar: close · [undo | redo | compare] · save
            Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(88.dp), contentAlignment = Alignment.CenterStart) {
                    if (session == null) RoundIcon(Icons.Filled.Close, "Close") { if (vm.edited) confirmExit = true else onExit() }
                }
                Spacer(Modifier.weight(1f))
                val undoOn = if (session != null) vm.canStepUndo else vm.canUndo
                val redoOn = if (session != null) vm.canStepRedo else vm.canRedo
                Row(
                    Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(Palette.Velvet)
                        .border(1.dp, Palette.Hairline, RoundedCornerShape(20.dp)).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PillIcon(Icons.AutoMirrored.Filled.Undo, if (session != null) "Undo last change" else "Undo", undoOn) {
                        if (session != null) vm.undoStep() else vm.undo()
                    }
                    PillDivider()
                    PillIcon(Icons.AutoMirrored.Filled.Redo, "Redo", redoOn) { if (session != null) vm.redoStep() else vm.redo() }
                    PillDivider()
                    Box(
                        Modifier.size(44.dp, 40.dp).pointerInput(Unit) {
                            detectTapGestures(onPress = { comparing = true; tryAwaitRelease(); comparing = false })
                        },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.Compare, "Hold to compare", tint = if (comparing) Palette.Blush else Palette.Pearl, modifier = Modifier.size(20.dp)) }
                }
                Spacer(Modifier.weight(1f))
                Box(Modifier.width(88.dp), contentAlignment = Alignment.CenterEnd) {
                    if (session == null) {
                        Box(
                            Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(Palette.Blush)
                                .clickable { showSave = true }.padding(horizontal = 18.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text("Save", color = Palette.BlushInk, fontWeight = FontWeight.SemiBold, fontSize = 15.sp) }
                    }
                }
            }

            // ---- photo
            Box(
                Modifier.weight(1f).fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp)
                    .clip(RoundedCornerShape(24.dp)).background(Palette.Velvet),
                contentAlignment = Alignment.Center,
            ) {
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
                        onHold = { comparing = it; if (it) showHint = false },
                        overlay = { m ->
                            if (comparing || tick < 0) return@ImageCanvas
                            when (val s = session) {
                                is StretchSession -> {
                                    val w = bmp.width.toFloat()
                                    val t = m.toScreen(0f, s.topShown); val b = m.toScreen(w, s.bottomShown)
                                    drawRect(Palette.Blush.copy(alpha = 0.12f), t, Size(b.x - t.x, b.y - t.y))
                                    for (y in listOf(s.topShown, s.bottomShown)) {
                                        val a = m.toScreen(0f, y); val e = m.toScreen(w, y)
                                        drawLine(Palette.Blush, a, e, strokeWidth = 2.dp.toPx())
                                        drawCircle(Palette.Pearl, 11.dp.toPx(), Offset((a.x + e.x) / 2f, a.y))
                                        drawCircle(Palette.Blush, 5.dp.toPx(), Offset((a.x + e.x) / 2f, a.y))
                                    }
                                }
                                is CropSession -> {
                                    val r = s.rect()
                                    val tl = m.toScreen(r[0], r[1]); val br = m.toScreen(r[0] + r[2], r[1] + r[3])
                                    val f0 = m.toScreen(0f, 0f); val f1 = m.toScreen(bmp.width.toFloat(), bmp.height.toFloat())
                                    val dim = Color(0xB30E0C10)
                                    drawRect(dim, f0, Size(f1.x - f0.x, tl.y - f0.y))
                                    drawRect(dim, Offset(f0.x, br.y), Size(f1.x - f0.x, f1.y - br.y))
                                    drawRect(dim, Offset(f0.x, tl.y), Size(tl.x - f0.x, br.y - tl.y))
                                    drawRect(dim, Offset(br.x, tl.y), Size(f1.x - br.x, br.y - tl.y))
                                    drawRect(Palette.Pearl, tl, Size(br.x - tl.x, br.y - tl.y), style = Stroke(1.5.dp.toPx()))
                                    for (k in 1..2) {
                                        val x = tl.x + (br.x - tl.x) * k / 3f; val y = tl.y + (br.y - tl.y) * k / 3f
                                        drawLine(Color(0x55F5F2F7), Offset(x, tl.y), Offset(x, br.y), 1.dp.toPx())
                                        drawLine(Color(0x55F5F2F7), Offset(tl.x, y), Offset(br.x, y), 1.dp.toPx())
                                    }
                                    val c = 18.dp.toPx(); val sw = 4.dp.toPx()
                                    for ((px, py, dx, dy) in listOf(
                                        listOf(tl.x, tl.y, 1f, 1f), listOf(br.x, tl.y, -1f, 1f), listOf(tl.x, br.y, 1f, -1f), listOf(br.x, br.y, -1f, -1f),
                                    )) {
                                        drawLine(Palette.Pearl, Offset(px, py), Offset(px + c * dx, py), sw, cap = StrokeCap.Round)
                                        drawLine(Palette.Pearl, Offset(px, py), Offset(px, py + c * dy), sw, cap = StrokeCap.Round)
                                    }
                                }
                                else -> {}
                            }
                            val p = vm.brush
                            val s = session
                            if (p != null && s != null && s.cursorRadius > 0f) {
                                val c = m.toScreen(p.x, p.y)
                                drawCircle(Color(0x66000000), s.cursorRadius * m.scale + 1.5.dp.toPx(), c, style = Stroke(1.dp.toPx()))
                                drawCircle(Palette.Pearl, s.cursorRadius * m.scale, c, style = Stroke(1.5.dp.toPx()))
                            }
                        },
                    )
                }
                if (comparing) {
                    Chip(if (session != null) "Before this tool" else "Before", Modifier.align(Alignment.TopCenter).padding(12.dp))
                } else if (showHint && session == null && vm.busy == null) {
                    Chip("Hold photo to compare", Modifier.align(Alignment.BottomCenter).padding(14.dp))
                }
                vm.busy?.let { label ->
                    Column(
                        Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xEB17151B)).padding(horizontal = 26.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(color = Palette.Blush, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.height(12.dp))
                        Text(label, color = Palette.Pearl, fontSize = 14.sp)
                    }
                }
                vm.message?.let { msg ->
                    LaunchedEffect(msg) { delay(3500); if (vm.message == msg) vm.message = null }
                    Text(
                        msg, color = Palette.Pearl, fontSize = 14.sp,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp).clip(RoundedCornerShape(16.dp))
                            .background(Palette.Smoke).clickable { vm.message = null }.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }

            // ---- bottom
            if (session == null) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    for (g in Group.entries) {
                        val sel = g == group
                        Column(
                            Modifier.clip(RoundedCornerShape(8.dp)).clickable { group = g }.padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.Start,
                        ) {
                            Text(g.label, color = if (sel) Palette.Pearl else Palette.Muted, fontSize = 15.sp,
                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium)
                            Spacer(Modifier.height(8.dp))
                            Box(Modifier.width(if (sel) 24.dp else 0.dp).height(2.dp).clip(RoundedCornerShape(1.dp)).background(Palette.Blush))
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 14.dp),
                    horizontalArrangement = if (group.tools.size >= 5) Arrangement.SpaceBetween else Arrangement.spacedBy(8.dp),
                ) {
                    for (t in group.tools) ToolButton(toolIcons.getValue(t), t.label, accent = t == ToolId.AUTO) { vm.startTool(t) }
                }
            } else {
                Column(
                    Modifier.fillMaxWidth().padding(top = 14.dp)
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(Palette.Velvet)
                        .padding(top = 16.dp, bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    androidx.compose.runtime.CompositionLocalProvider(LocalCheckpoint provides vm::checkpoint) {
                        ToolPanel(vm, session)
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        RoundIcon(Icons.Filled.Close, "Cancel") { vm.cancel() }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(session.tool.label, color = Palette.Pearl, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            if (vm.canStepUndo) {
                                Text("Reset", color = Palette.Blush, fontSize = 12.sp,
                                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { vm.resetSession() }.padding(horizontal = 8.dp, vertical = 2.dp))
                            }
                        }
                        Box(
                            Modifier.size(48.dp).clip(CircleShape).background(Palette.Blush).clickable { vm.apply() }
                                .semantics { contentDescription = "Apply" },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Filled.Check, null, tint = Palette.BlushInk, modifier = Modifier.size(22.dp)) }
                    }
                }
            }
        }

        if (showSave) SaveSheet(vm) { showSave = false }
    }

    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("Leave without saving?", color = Palette.Pearl) },
            text = { Text("Your edits on this photo will be lost.", color = Palette.Muted) },
            confirmButton = { TextButton(onClick = { confirmExit = false; vm.save { onExit() } }) { Text("Save & close", color = Palette.Blush) } },
            dismissButton = { TextButton(onClick = { confirmExit = false; onExit() }) { Text("Discard", color = Palette.Muted) } },
            containerColor = Palette.Velvet,
            shape = RoundedCornerShape(28.dp),
        )
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Palette.Pearl, modifier = Modifier.size(22.dp)) }
}

@Composable
private fun PillIcon(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp, 40.dp).clickable(enabled = enabled, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (enabled) Palette.Pearl else Palette.Faint, modifier = Modifier.size(20.dp)) }
}

@Composable
private fun PillDivider() {
    Box(Modifier.width(1.dp).height(18.dp).background(Color(0x1AFFFFFF)))
}

@Composable
private fun Chip(text: String, modifier: Modifier) {
    Text(
        text, color = Palette.Pearl, fontSize = 12.sp,
        modifier = modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xB80E0C10)).padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun SaveSheet(vm: EditorViewModel, onDismiss: () -> Unit) {
    var social by remember { mutableStateOf(false) }
    val quiet = remember { MutableInteractionSource() }
    Box(
        Modifier.fillMaxSize().background(Color(0x8C08070A)).clickable(interactionSource = quiet, indication = null) { onDismiss() },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)).background(Palette.Velvet)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Palette.Track))
            Row(verticalAlignment = Alignment.CenterVertically) {
                vm.display?.let {
                    Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop,
                        modifier = Modifier.size(84.dp, 108.dp).clip(RoundedCornerShape(16.dp)))
                }
                Spacer(Modifier.width(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Looking good.", color = Palette.Pearl, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp)
                    val n = vm.editCount
                    val size = vm.currentSize
                    Text(
                        (if (n == 0) "No edits yet" else if (n == 1) "1 edit" else "$n edits") +
                            (size?.let { " · ${it.first} × ${it.second} px" } ?: ""),
                        color = Palette.Muted, fontSize = 14.sp,
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Size", color = Palette.Muted, fontSize = 13.sp)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Palette.Ink).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SizeOption("Full quality", vm.currentSize?.let { "${maxOf(it.first, it.second)} px" } ?: "", !social, Modifier.weight(1f)) { social = false }
                    SizeOption("For social", "1080 px wide", social, Modifier.weight(1f)) { social = true }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(18.dp)).background(Palette.Blush)
                        .clickable { vm.save(social) { onDismiss() } },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.FileDownload, null, tint = Palette.BlushInk, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Save to Photos", color = Palette.BlushInk, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SheetButton(Icons.Outlined.Share, "Share", Modifier.weight(1f)) { vm.share(social); onDismiss() }
                    SheetButton(Icons.Outlined.Edit, "Keep editing", Modifier.weight(1f)) { onDismiss() }
                }
            }
            Text("Saves to Pictures › Chucho Fix+", color = Palette.Muted, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

@Composable
private fun SizeOption(title: String, sub: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.height(52.dp).clip(RoundedCornerShape(14.dp)).background(if (selected) Palette.Smoke else Color.Transparent)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(title, color = if (selected) Palette.Pearl else Palette.Muted, fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
        Text(sub, color = Palette.Muted, fontSize = 12.sp)
    }
}

@Composable
private fun SheetButton(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(52.dp).clip(RoundedCornerShape(16.dp)).background(Palette.Smoke).clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Palette.Pearl, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = Palette.Pearl, fontSize = 15.sp, fontWeight = FontWeight.Medium)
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
