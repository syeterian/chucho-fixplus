package com.chucho.fixplus.editor

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chucho.fixplus.core.Adjust
import com.chucho.fixplus.core.FaceLm
import com.chucho.fixplus.core.Filters
import com.chucho.fixplus.core.Img
import com.chucho.fixplus.core.PoseLm
import com.chucho.fixplus.core.Pt
import com.chucho.fixplus.io.ImageIO
import com.chucho.fixplus.ml.Vision
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class EditorViewModel(app: Application) : AndroidViewModel(app) {

    var current: Img? = null
        private set
    var display by mutableStateOf<Bitmap?>(null)
        private set
    var original by mutableStateOf<Bitmap?>(null)
        private set
    var session by mutableStateOf<Session?>(null)
        private set
    var busy by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<String?>(null)
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set
    var edited by mutableStateOf(false)
        private set
    var brush by mutableStateOf<Pt?>(null)
        private set
    var filterThumbs by mutableStateOf<List<Bitmap>>(emptyList())
        private set
    /** How many tool edits are applied to this photo right now. */
    var editCount by mutableStateOf(0)
        private set
    /** Photos saved by this app, newest first, for the home screen. */
    var recent by mutableStateOf<List<Pair<Uri, Bitmap>>>(emptyList())
        private set
    /** The photo as it was when the open tool started (for hold-to-compare inside a tool). */
    var sessionBefore by mutableStateOf<Bitmap?>(null)
        private set
    var canStepUndo by mutableStateOf(false)
        private set
    var canStepRedo by mutableStateOf(false)
        private set
    /** Bumped on every display change so overlays redraw. */
    var tick by mutableStateOf(0)
        private set

    private val steps = ArrayDeque<Any>()
    private val redoSteps = ArrayDeque<Any>()
    private val undo = ArrayDeque<Bitmap>()
    private val redo = ArrayDeque<Bitmap>()
    private val lock = Mutex()
    private val renders = Channel<Unit>(Channel.CONFLATED)

    // ML results for the current image, computed on demand
    private var faceDone = false
    private var face: FaceLm? = null
    private var poseDone = false
    private var pose: PoseLm? = null
    private var personDone = false
    private var person: FloatArray? = null

    init {
        viewModelScope.launch(Dispatchers.Default) {
            for (r in renders) {
                val s = session ?: continue
                try {
                    val t0 = System.nanoTime()
                    val out = lock.withLock { if (session === s) s.render() else null } ?: continue
                    val t1 = System.nanoTime()
                    val bmp = ImageIO.toBitmap(out)
                    android.util.Log.d("ChuchoPerf", "${s.tool} render=${(t1 - t0) / 1_000_000}ms bitmap=${(System.nanoTime() - t1) / 1_000_000}ms ${out.w}x${out.h}")
                    val gestureDone = s.wantsCheckpoint
                    if (gestureDone) s.wantsCheckpoint = false
                    withContext(Dispatchers.Main) {
                        if (session === s) {
                            display = bmp; tick++
                            if (gestureDone) checkpoint()
                        }
                    }
                } catch (oom: OutOfMemoryError) {
                    System.gc()
                    withContext(Dispatchers.Main) { message = "Not enough memory for that — tap ✓ or ✕ on this tool, then try again." }
                } catch (t: Throwable) {
                    android.util.Log.e("Chucho", "render failed", t)
                    withContext(Dispatchers.Main) { message = "Something went wrong: ${t.message ?: t.javaClass.simpleName}" }
                }
            }
        }
    }

    val hasImage get() = current != null

    fun open(uri: Uri, onDone: (Boolean) -> Unit) {
        busy = "Opening photo…"
        viewModelScope.launch {
            val img = runCatching { withContext(Dispatchers.IO) { ImageIO.load(getApplication(), uri) } }
            busy = null
            img.onSuccess {
                undo.clear(); redo.clear(); session = null; editCount = 0
                setCurrent(it)
                original = display
                edited = false
                syncHistory()
                onDone(true)
            }.onFailure {
                message = "Couldn't open that photo"
                onDone(false)
            }
        }
    }

    private fun setCurrent(img: Img) {
        current = img
        faceDone = false; poseDone = false; personDone = false
        face = null; pose = null; person = null
        display = ImageIO.toBitmap(img)
        tick++
    }

    private suspend fun needFace(): FaceLm? {
        if (!faceDone) { val b = display!!; face = withContext(Dispatchers.Default) { Vision.face(b) }; faceDone = true }
        return face
    }
    private suspend fun needPose(): PoseLm? {
        if (!poseDone) { val b = display!!; pose = withContext(Dispatchers.Default) { Vision.pose(b) }; poseDone = true }
        return pose
    }
    private suspend fun needPerson(): FloatArray? {
        if (!personDone) { val b = display!!; person = withContext(Dispatchers.Default) { Vision.person(b) }; personDone = true }
        return person
    }

    fun startTool(tool: ToolId) {
        val base = current ?: return
        if (busy != null) return
        viewModelScope.launch {
            busy = when (tool) {
                ToolId.FACE, ToolId.MAKEUP, ToolId.AUTO, ToolId.RETOUCH -> "Finding the face…"
                ToolId.BODY -> "Finding the body…"
                ToolId.BACKGROUND -> "Finding the person…"
                else -> null
            }
            val s: Session = when (tool) {
                ToolId.AUTO -> AutoSession(base, needFace(), needPerson())
                ToolId.FACE -> FaceSession(base, needFace())
                ToolId.BODY -> BodySession(base, needPose())
                ToolId.RESHAPE -> ReshapeSession(base)
                ToolId.STRETCH -> StretchSession(base)
                ToolId.RETOUCH -> RetouchSession(base, needFace(), needPerson())
                ToolId.MAKEUP -> MakeupSession(base, needFace())
                ToolId.RECOLOR -> RecolorSession(base)
                ToolId.BACKGROUND -> BackgroundSession(base, needPerson())
                ToolId.EFFECTS -> EffectsSession(base)
                ToolId.FILTERS -> FilterSession(base)
                ToolId.ADJUST -> AdjustSession(base)
                ToolId.TEXT -> TextSession(base)
                ToolId.CROP -> CropSession(base)
            }
            busy = null
            when {
                s is FaceSession && s.face == null -> message = "No face found — try a clearer, front-facing photo. Reshape works on anything."
                s is MakeupSession && s.face == null -> message = "No face found for makeup."
                s is BodySession && s.pose == null -> message = "Couldn't find a body (shoulders and hips need to be visible). Try Reshape or Stretch."
                s is BackgroundSession && s.person == null -> message = "Couldn't separate the person from the background."
            }
            brush = null
            sessionBefore = display
            session = s
            steps.clear(); redoSteps.clear()
            s.snapshot()?.let { steps.addLast(it) }
            syncSteps()
            if (s is FilterSession) makeThumbs(s)
            rerender()
        }
    }

    private fun makeThumbs(s: FilterSession) {
        viewModelScope.launch(Dispatchers.Default) {
            val small = s.small
            val thumbs = Filters.all.map { ImageIO.toBitmap(Adjust.apply(small, it.params)) }
            withContext(Dispatchers.Main) { if (session === s) filterThumbs = thumbs }
        }
    }

    fun rerender() { renders.trySend(Unit) }

    /** Record an undo step for the open tool (after a slider release, a tap, or a finished stroke). */
    fun checkpoint() {
        val s = session ?: return
        val snap = s.snapshot() ?: return
        if (steps.lastOrNull() == snap) return
        steps.addLast(snap)
        while (steps.size > 50) steps.removeFirst()
        redoSteps.clear()
        syncSteps()
    }

    /** Back to how the tool started (recorded as an undo step, so it can be undone too). */
    fun resetSession() {
        val s = session ?: return
        val first = steps.firstOrNull() ?: return
        s.restore(first)
        checkpoint()
        rerender()
    }

    val currentSize: Pair<Int, Int>? get() = current?.let { it.w to it.h }

    fun loadRecent() {
        viewModelScope.launch(Dispatchers.IO) {
            val ctx = getApplication<Application>()
            val items = ImageIO.recentEdits(ctx).mapNotNull { u -> ImageIO.thumbnail(ctx, u, 360)?.let { u to it } }
            withContext(Dispatchers.Main) { recent = items }
        }
    }

    fun undoStep() {
        val s = session ?: return
        if (steps.size < 2) return
        redoSteps.addLast(steps.removeLast())
        s.restore(steps.last())
        syncSteps(); rerender()
    }

    fun redoStep() {
        val s = session ?: return
        val next = redoSteps.removeLastOrNull() ?: return
        steps.addLast(next)
        s.restore(next)
        syncSteps(); rerender()
    }

    private fun syncSteps() { canStepUndo = steps.size > 1; canStepRedo = redoSteps.isNotEmpty() }

    /** What hold-to-compare shows: inside a tool, the photo before this tool; otherwise the original. */
    val beforeBitmap: Bitmap? get() = if (session != null) sessionBefore ?: original else original

    fun touch(ev: TouchEv) {
        val s = session ?: return
        if (!s.acceptsTouch) return
        s.events.add(ev)
        brush = if (ev.kind == TouchKind.UP) null else Pt(ev.x, ev.y)
        rerender()
    }

    fun cancel() {
        session = null
        steps.clear(); redoSteps.clear(); syncSteps()
        brush = null
        current?.let { display = ImageIO.toBitmap(it); tick++ }
    }

    fun apply() {
        val s = session ?: return
        busy = "Applying…"
        viewModelScope.launch {
            val out = runCatching { withContext(Dispatchers.Default) { lock.withLock { s.finish() } } }
            busy = null
            out.onSuccess { img ->
                current?.let { push(undo, it) }
                redo.clear()
                session = null
                brush = null
                steps.clear(); redoSteps.clear(); syncSteps()
                setCurrent(img)
                edited = true
                editCount++
                syncHistory()
            }.onFailure { message = "Couldn't apply: ${it.message}" }
        }
    }

    fun undo() {
        if (session != null || undo.isEmpty()) return
        current?.let { push(redo, it) }
        setCurrent(ImageIO.toImg(undo.removeLast()))
        editCount = (editCount - 1).coerceAtLeast(0)
        syncHistory()
    }

    fun redo() {
        if (session != null || redo.isEmpty()) return
        current?.let { push(undo, it) }
        setCurrent(ImageIO.toImg(redo.removeLast()))
        editCount++
        syncHistory()
    }

    private fun push(stack: ArrayDeque<Bitmap>, img: Img) {
        stack.addLast(ImageIO.toBitmap(img))
        val limit = if (img.w.toLong() * img.h > 4_000_000L) 6 else 10
        while (stack.size > limit) stack.removeFirst()
    }

    private fun syncHistory() { canUndo = undo.isNotEmpty(); canRedo = redo.isNotEmpty() }

    fun save(social: Boolean = false, onSaved: () -> Unit = {}) {
        val full = current ?: return
        busy = "Saving…"
        viewModelScope.launch {
            val r = runCatching { withContext(Dispatchers.IO) { ImageIO.saveToGallery(getApplication(), if (social) ImageIO.forSocial(full) else full) } }
            busy = null
            r.onSuccess { message = "Saved to Pictures › Chucho Fix+"; edited = false; loadRecent(); onSaved() }
                .onFailure { message = "Couldn't save: ${it.message}" }
        }
    }

    fun share(social: Boolean = false) {
        val full = current ?: return
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { ImageIO.share(getApplication(), if (social) ImageIO.forSocial(full) else full) } }
                .onFailure { message = "Couldn't share: ${it.message}" }
        }
    }

    fun close() {
        session = null; current = null; display = null; original = null
        undo.clear(); redo.clear(); syncHistory(); edited = false; editCount = 0
        loadRecent()
    }
}
