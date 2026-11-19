package com.chucho.fixplus.editor

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.chucho.fixplus.core.Adjust
import com.chucho.fixplus.core.AdjustParams
import com.chucho.fixplus.core.Background
import com.chucho.fixplus.core.BgMode
import com.chucho.fixplus.core.BodyKnob
import com.chucho.fixplus.core.BodyShape
import com.chucho.fixplus.core.Effect
import com.chucho.fixplus.core.Effects
import com.chucho.fixplus.core.FaceKnob
import com.chucho.fixplus.core.FaceLm
import com.chucho.fixplus.core.FaceShape
import com.chucho.fixplus.core.Filters
import com.chucho.fixplus.core.Img
import com.chucho.fixplus.core.Masks
import com.chucho.fixplus.core.PoseLm
import com.chucho.fixplus.core.Pt
import com.chucho.fixplus.core.Retouch
import com.chucho.fixplus.core.WarpField
import com.chucho.fixplus.core.blendMask
import com.chucho.fixplus.core.blue
import com.chucho.fixplus.core.blurImg
import com.chucho.fixplus.core.bounds
import com.chucho.fixplus.core.centroid
import com.chucho.fixplus.core.crop
import com.chucho.fixplus.core.flipH
import com.chucho.fixplus.core.green
import com.chucho.fixplus.core.mix
import com.chucho.fixplus.core.push
import com.chucho.fixplus.core.red
import com.chucho.fixplus.core.restore
import com.chucho.fixplus.core.rgb
import com.chucho.fixplus.core.rotate90
import com.chucho.fixplus.core.scaleAt
import com.chucho.fixplus.core.stretchBand
import com.chucho.fixplus.io.ImageIO
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class ToolId(val label: String) {
    AUTO("Auto"), FACE("Face"), BODY("Body"), RESHAPE("Reshape"), STRETCH("Stretch"), RETOUCH("Retouch"),
    MAKEUP("Makeup"), RECOLOR("Recolor"), BACKGROUND("Background"), EFFECTS("Effects"), FILTERS("Filters"),
    ADJUST("Adjust"), TEXT("Text"), CROP("Crop"),
}

enum class TouchKind { DOWN, MOVE, UP }
data class TouchEv(val kind: TouchKind, val x: Float, val y: Float)

/** A finished brush stroke with the settings it was painted with, so it can be replayed after an undo. */
data class Stroke(val params: Any, val pts: List<TouchEv>)

/**
 * One open tool. render() and finish() run on a worker thread, one at a time.
 * snapshot()/restore() give every tool step-by-step undo while it is open.
 */
abstract class Session(val base: Img) {
    abstract val tool: ToolId
    open val acceptsTouch: Boolean get() = false
    /** Brush radius in image pixels for the on-screen cursor (0 = no cursor). */
    open val cursorRadius: Float get() = 0f
    val events = ConcurrentLinkedQueue<TouchEv>()
    val minSide get() = min(base.w, base.h).toFloat()

    /** Set by the worker when a gesture finished, so the editor records an undo step. */
    @Volatile var wantsCheckpoint = false

    abstract fun render(): Img
    open fun finish(): Img = render()

    /** Immutable, comparable picture of the tool's settings (null = no undo for this tool). */
    abstract fun snapshot(): Any?
    abstract fun restore(state: Any)

    protected inline fun drain(block: (TouchEv) -> Unit) {
        while (true) {
            val e = events.poll() ?: break
            block(e)
            if (e.kind == TouchKind.UP) wantsCheckpoint = true
        }
    }
}

/** Base for brush tools: strokes are recorded so undo can rebuild the result from scratch. */
abstract class StrokeSession(base: Img) : Session(base) {
    @Volatile var strokes: List<Stroke> = emptyList()
        private set
    @Volatile private var replay: List<Stroke>? = null
    private var live = ArrayList<TouchEv>()
    private var liveParams: Any? = null

    /** The settings a new stroke is painted with (read on the worker). */
    protected abstract fun strokeParams(): Any
    /** Clear every painted effect back to the untouched state. */
    protected abstract fun resetPaint()
    /** Apply one touch event of a stroke using its recorded settings. */
    protected abstract fun paint(e: TouchEv, params: Any, prev: TouchEv?)

    protected fun addStroke(s: Stroke) { strokes = strokes + s }

    /** Drain new touches (painting them live) and handle a pending undo/redo rebuild. */
    protected fun processStrokes() {
        replay?.let { target ->
            replay = null
            events.clear()
            live = ArrayList(); liveParams = null
            resetPaint()
            for (s in target) {
                var prev: TouchEv? = null
                for (e in s.pts) { paint(e, s.params, prev); prev = e }
            }
            strokes = target
        }
        drain { e ->
            if (e.kind == TouchKind.DOWN || liveParams == null) { live = ArrayList(); liveParams = strokeParams() }
            val p = liveParams!!
            paint(e, p, live.lastOrNull())
            live.add(e)
            if (e.kind == TouchKind.UP) { addStroke(Stroke(p, live.toList())); live = ArrayList(); liveParams = null }
        }
    }

    protected fun requestReplay(target: List<Stroke>) { replay = target }
}

// ---------------------------------------------------------------- Auto beautify

class AutoSession(base: Img, private val face: FaceLm?, private val person: FloatArray?) : Session(base) {
    override val tool = ToolId.AUTO
    var amount by mutableFloatStateOf(0.6f)
    private val smoothed by lazy { Retouch.smoothSurface(base) }
    private val skin by lazy { Retouch.skinMask(base, person, face?.featureMask(base.w, base.h)) }
    private val teeth by lazy { Retouch.teethEffect(base) }
    private val mouth by lazy {
        FloatArray(base.w * base.h).also { m ->
            face?.let { if (it.upperLipBottom.size >= 3) Masks.fillPolygon(m, base.w, base.h, it.mouthInner, 2) }
        }
    }
    private val field by lazy { WarpField(base.w, base.h) }

    override fun render(): Img {
        val a = amount
        if (a <= 0f) return base
        var img = blendMask(base, smoothed, skin, 0.8f * a)
        if (face != null) {
            img = blendMask(img, teeth, mouth, 0.7f * a)
            field.clear()
            FaceShape.build(field, face, mapOf(FaceKnob.SLIM to 0.4f * a, FaceKnob.EYES to 0.35f * a, FaceKnob.NOSE to 0.25f * a, FaceKnob.VJAW to 0.25f * a))
            img = field.render(img)
        }
        return Adjust.apply(img, AdjustParams(brightness = 0.08f * a, shadows = 0.15f * a, vibrance = 0.12f * a, warmth = 0.05f * a))
    }

    override fun snapshot(): Any = amount
    override fun restore(state: Any) { amount = state as Float }
}

// ---------------------------------------------------------------- Face

class FaceSession(base: Img, val face: FaceLm?) : Session(base) {
    override val tool = ToolId.FACE
    val values = mutableStateMapOf<FaceKnob, Float>()
    var selected by mutableStateOf(FaceKnob.SLIM)
    private val field by lazy { WarpField(base.w, base.h) }

    override fun render(): Img {
        val f = face ?: return base
        val v = values.toMap()
        if (v.values.all { it == 0f }) return base
        field.clear()
        FaceShape.build(field, f, v)
        return field.render(base)
    }

    override fun snapshot(): Any = values.toMap()
    override fun restore(state: Any) {
        @Suppress("UNCHECKED_CAST") val m = state as Map<FaceKnob, Float>
        values.clear(); values.putAll(m)
    }
}

// ---------------------------------------------------------------- Body

class BodySession(base: Img, val pose: PoseLm?) : Session(base) {
    override val tool = ToolId.BODY
    val values = mutableStateMapOf<BodyKnob, Float>()
    var selected by mutableStateOf(BodyKnob.SLIM)
    private val field by lazy { WarpField(base.w, base.h) }

    override fun render(): Img {
        val p = pose ?: return base
        val v = values.toMap()
        if (v.values.all { it == 0f }) return base
        field.clear()
        val band = BodyShape.build(field, p, v)
        val warped = field.render(base)
        val legs = v[BodyKnob.LEGS] ?: 0f
        return if (band != null && legs != 0f) stretchBand(warped, band.first, band.second, 1f + legs * 0.16f) else warped
    }

    override fun snapshot(): Any = values.toMap()
    override fun restore(state: Any) {
        @Suppress("UNCHECKED_CAST") val m = state as Map<BodyKnob, Float>
        values.clear(); values.putAll(m)
    }
}

// ---------------------------------------------------------------- Reshape (liquify)

enum class ReshapeMode(val label: String) { PUSH("Push"), ENLARGE("Enlarge"), SHRINK("Shrink"), RESTORE("Restore") }

class ReshapeSession(base: Img) : StrokeSession(base) {
    override val tool = ToolId.RESHAPE
    override val acceptsTouch get() = true
    var mode by mutableStateOf(ReshapeMode.PUSH)
    var size by mutableFloatStateOf(0.35f)
    var strength by mutableFloatStateOf(0.6f)
    private val field = WarpField(base.w, base.h)
    override val cursorRadius get() = minSide * (0.03f + size * 0.22f)

    private data class P(val mode: ReshapeMode, val r: Float, val strength: Float)

    fun reset() { requestReplay(emptyList()); wantsCheckpoint = true }

    override fun strokeParams(): Any = P(mode, cursorRadius, strength)
    override fun resetPaint() = field.clear()
    override fun paint(e: TouchEv, params: Any, prev: TouchEv?) {
        val p = params as P
        val b = Pt(e.x, e.y)
        val a = if (prev == null || e.kind == TouchKind.DOWN) b else Pt(prev.x, prev.y)
        if (e.kind == TouchKind.UP) return
        when (p.mode) {
            ReshapeMode.PUSH -> if (a != b) field.push(a, b, p.r, 0.35f + p.strength * 0.6f)
            ReshapeMode.ENLARGE -> field.scaleAt(b.x, b.y, p.r, 0.015f + p.strength * 0.05f)
            ReshapeMode.SHRINK -> field.scaleAt(b.x, b.y, p.r, -(0.015f + p.strength * 0.05f))
            ReshapeMode.RESTORE -> field.restore(b.x, b.y, p.r, 0.15f + p.strength * 0.4f)
        }
    }

    override fun render(): Img {
        processStrokes()
        return field.render(base)
    }

    override fun snapshot(): Any = strokes
    override fun restore(state: Any) {
        @Suppress("UNCHECKED_CAST") requestReplay(state as List<Stroke>)
    }
}

// ---------------------------------------------------------------- Stretch (height / legs)

class StretchSession(base: Img) : Session(base) {
    override val tool = ToolId.STRETCH
    override val acceptsTouch get() = true
    var top by mutableFloatStateOf(base.h * 0.5f)
    var bottom by mutableFloatStateOf(base.h * 0.92f)
    var amount by mutableFloatStateOf(0f)   // -0.3..0.5
    private var dragging = 0

    val factor get() = 1f + amount
    /** Lines in the displayed (stretched) image. */
    val topShown get() = top
    val bottomShown get() = top + (bottom - top) * factor

    override fun render(): Img {
        drain { e ->
            when (e.kind) {
                TouchKind.DOWN -> dragging = if (abs(e.y - topShown) < abs(e.y - bottomShown)) 1 else 2
                TouchKind.MOVE -> if (dragging == 1) {
                    top = e.y.coerceIn(0f, bottom - 20f)
                } else if (dragging == 2) {
                    bottom = (top + (e.y - top) / factor).coerceIn(top + 20f, base.h.toFloat())
                }
                TouchKind.UP -> dragging = 0
            }
        }
        if (amount == 0f) return base
        return stretchBand(base, top.toInt(), bottom.toInt(), factor)
    }

    override fun snapshot(): Any = Triple(top, bottom, amount)
    override fun restore(state: Any) {
        val (t, b, a) = state as Triple<*, *, *>
        events.clear(); top = t as Float; bottom = b as Float; amount = a as Float
    }
}

// ---------------------------------------------------------------- Retouch

enum class RetouchMode(val label: String) { SMOOTH("Smooth"), HEAL("Blemish"), TEETH("Teeth"), EYEBAGS("Eye bags"), TONE("Skin tone") }

class RetouchSession(base: Img, private val face: FaceLm?, private val person: FloatArray?) : StrokeSession(base) {
    override val tool = ToolId.RETOUCH
    var mode by mutableStateOf(RetouchMode.SMOOTH)
    var smoothAmount by mutableFloatStateOf(0.5f)
    var tone by mutableFloatStateOf(0f)
    var size by mutableFloatStateOf(0.3f)
    var erase by mutableStateOf(false)
    override val acceptsTouch get() = mode != RetouchMode.TONE
    override val cursorRadius get() = if (mode == RetouchMode.HEAL) minSide * (0.008f + size * 0.04f) else minSide * (0.02f + size * 0.12f)

    private val n = base.w * base.h
    private val smoothed by lazy { Retouch.smoothSurface(base) }
    private val skin by lazy { Retouch.skinMask(base, person, face?.featureMask(base.w, base.h)) }
    private val teethFx by lazy { Retouch.teethEffect(base) }
    private val bagsFx by lazy { Retouch.lighten(smoothed, 0.1f) }
    private val combined by lazy { FloatArray(n) }
    private var smoothBrush: FloatArray? = null
    private var teethMask: FloatArray? = null
    private var bagsMask: FloatArray? = null
    private val heals = ArrayList<Triple<Float, Float, Float>>()
    @Volatile private var autoTeeth = false

    private data class P(val mode: RetouchMode, val r: Float, val erase: Boolean)
    private object AutoTeeth

    val hasFace get() = face != null
    fun requestAutoTeeth() { autoTeeth = true }

    override fun strokeParams(): Any = P(mode, cursorRadius, erase)

    override fun resetPaint() {
        smoothBrush = null; teethMask = null; bagsMask = null; heals.clear()
    }

    private fun fillAutoTeeth() {
        face?.let { f ->
            if (f.upperLipBottom.size >= 3) {
                val m = teethMask ?: FloatArray(n).also { teethMask = it }
                Masks.fillPolygon(m, base.w, base.h, f.mouthInner, 2)
            }
        }
    }

    override fun paint(e: TouchEv, params: Any, prev: TouchEv?) {
        if (params === AutoTeeth) { fillAutoTeeth(); return }
        val p = params as P
        if (p.mode == RetouchMode.HEAL) {
            if (e.kind == TouchKind.DOWN) heals.add(Triple(e.x, e.y, p.r))
            return
        }
        val target = when (p.mode) {
            RetouchMode.SMOOTH -> smoothBrush ?: FloatArray(n).also { smoothBrush = it }
            RetouchMode.TEETH -> teethMask ?: FloatArray(n).also { teethMask = it }
            RetouchMode.EYEBAGS -> bagsMask ?: FloatArray(n).also { bagsMask = it }
            else -> return
        }
        when (e.kind) {
            TouchKind.DOWN -> Masks.dab(target, base.w, base.h, e.x, e.y, p.r, 0.2f, p.erase)
            TouchKind.MOVE -> Masks.stroke(target, base.w, base.h, if (prev != null) Pt(prev.x, prev.y) else Pt(e.x, e.y), Pt(e.x, e.y), p.r, 0.2f, p.erase)
            TouchKind.UP -> {}
        }
    }

    override fun render(): Img {
        if (autoTeeth) {
            autoTeeth = false
            fillAutoTeeth()
            addStroke(Stroke(AutoTeeth, listOf(TouchEv(TouchKind.DOWN, 0f, 0f))))
            wantsCheckpoint = true
        }
        processStrokes()

        var img = base
        val sb = smoothBrush
        if (smoothAmount > 0f || sb != null) {
            val sk = skin
            val m = combined
            val amt = smoothAmount
            for (i in 0 until n) m[i] = max(sk[i] * amt, sb?.get(i) ?: 0f)
            img = blendMask(img, smoothed, m, 1f)
        }
        teethMask?.let { img = blendMask(img, teethFx, it, 0.85f) }
        bagsMask?.let { img = blendMask(img, bagsFx, it, 0.8f) }
        if (tone != 0f) img = Retouch.skinTone(img, skin, tone)
        if (heals.isNotEmpty()) {
            if (img === base) img = base.copy()
            for ((x, y, rr) in heals) Retouch.heal(img, x, y, rr)
        }
        return img
    }

    private data class Snap(val strokes: List<Stroke>, val smooth: Float, val tone: Float)
    override fun snapshot(): Any = Snap(strokes, smoothAmount, tone)
    override fun restore(state: Any) {
        val s = state as Snap
        smoothAmount = s.smooth; tone = s.tone
        requestReplay(s.strokes)
    }
}

// ---------------------------------------------------------------- Makeup

enum class MakeupPart(val label: String, val defaultColor: Int) {
    LIPS("Lipstick", 0xFFC2185B.toInt()), BLUSH("Blush", 0xFFFF7A8A.toInt()), SHADOW("Eyeshadow", 0xFF8E5BA8.toInt()), BROWS("Brows", 0xFF3B2A20.toInt()),
}

class MakeupSession(base: Img, val face: FaceLm?) : Session(base) {
    override val tool = ToolId.MAKEUP
    var selected by mutableStateOf(MakeupPart.LIPS)
    val colors = mutableStateMapOf<MakeupPart, Int>().apply { MakeupPart.entries.forEach { put(it, it.defaultColor) } }
    val amounts = mutableStateMapOf<MakeupPart, Float>()
    private val masks = HashMap<MakeupPart, FloatArray>()

    private fun maskFor(part: MakeupPart, f: FaceLm): FloatArray = masks.getOrPut(part) {
        val w = base.w; val h = base.h
        val m = FloatArray(w * h)
        val feather = max(2, (f.width / 70).toInt())
        when (part) {
            MakeupPart.LIPS -> if (f.upperLipTop.isNotEmpty() && f.lowerLipBottom.isNotEmpty()) {
                Masks.fillPolygon(m, w, h, f.lipsOuter, feather)
                if (f.upperLipBottom.size >= 3) {
                    val inner = FloatArray(w * h)
                    Masks.fillPolygon(inner, w, h, f.mouthInner, 1)
                    Masks.subtract(m, inner)
                }
            }
            MakeupPart.BLUSH -> {
                val c = f.center
                for (e in f.eyes()) {
                    val ec = centroid(e)
                    val side = if (ec.x < c.x) -1f else 1f
                    val cx = ec.x + side * f.width * 0.06f
                    val cy = ec.y + f.height * 0.2f
                    Masks.fillEllipse(m, w, h, cx, cy, f.width * 0.15f, f.height * 0.1f)
                }
            }
            MakeupPart.SHADOW -> {
                for (e in f.eyes()) {
                    val b = bounds(e)
                    val ec = centroid(e)
                    Masks.fillEllipse(m, w, h, ec.x, ec.y - b.height * 0.7f, b.width * 0.7f, b.height * 1.25f)
                    val eye = FloatArray(w * h)
                    Masks.fillPolygon(eye, w, h, Masks.grow(Masks.outline(e), 1.05f), 1)
                    Masks.subtract(m, eye)
                }
            }
            MakeupPart.BROWS -> for (b in listOf(f.leftBrow, f.rightBrow)) if (b.size >= 3) Masks.fillPolygon(m, w, h, Masks.outline(b), feather / 2 + 1)
        }
        m
    }

    override fun render(): Img {
        val f = face ?: return base
        var img = base
        for (part in MakeupPart.entries) {
            val a = amounts[part] ?: 0f
            if (a <= 0f) continue
            val m = maskFor(part, f)
            val color = colors[part] ?: part.defaultColor
            val out = Img(img.w, img.h)
            for (i in img.px.indices) {
                val k = m[i] * a
                val c = img.px[i]
                out.px[i] = if (k <= 0.002f) c else when (part) {
                    MakeupPart.LIPS -> Retouch.recolorPixel(c, color, k * 0.75f)
                    MakeupPart.BLUSH -> mix(c, color, k * 0.32f)
                    MakeupPart.SHADOW -> mix(c, rgb(red(c) * red(color) / 255f, green(c) * green(color) / 255f, blue(c) * blue(color) / 255f), k * 0.7f)
                    MakeupPart.BROWS -> mix(c, rgb(red(color) * 0.5f + red(c) * 0.3f, green(color) * 0.5f + green(c) * 0.3f, blue(color) * 0.5f + blue(c) * 0.3f), k * 0.6f)
                }
            }
            img = out
        }
        return img
    }

    override fun snapshot(): Any = colors.toMap() to amounts.toMap()
    override fun restore(state: Any) {
        @Suppress("UNCHECKED_CAST")
        val pair = state as Pair<Map<MakeupPart, Int>, Map<MakeupPart, Float>>
        colors.clear(); colors.putAll(pair.first); amounts.clear(); amounts.putAll(pair.second)
    }
}

// ---------------------------------------------------------------- Recolor brush (hair, eyes, clothes)

class RecolorSession(base: Img) : StrokeSession(base) {
    override val tool = ToolId.RECOLOR
    override val acceptsTouch get() = true
    var color by mutableStateOf(0xFF8E3B2E.toInt())
    var amount by mutableFloatStateOf(0.7f)
    var size by mutableFloatStateOf(0.3f)
    var erase by mutableStateOf(false)
    override val cursorRadius get() = minSide * (0.01f + size * 0.12f)
    private val mask = FloatArray(base.w * base.h)

    private data class P(val r: Float, val erase: Boolean)

    override fun strokeParams(): Any = P(cursorRadius, erase)
    override fun resetPaint() = mask.fill(0f)
    override fun paint(e: TouchEv, params: Any, prev: TouchEv?) {
        val p = params as P
        when (e.kind) {
            TouchKind.DOWN -> Masks.dab(mask, base.w, base.h, e.x, e.y, p.r, 0.3f, p.erase)
            TouchKind.MOVE -> Masks.stroke(mask, base.w, base.h, if (prev != null) Pt(prev.x, prev.y) else Pt(e.x, e.y), Pt(e.x, e.y), p.r, 0.3f, p.erase)
            TouchKind.UP -> {}
        }
    }

    override fun render(): Img {
        processStrokes()
        return Retouch.recolor(base, mask, color, amount)
    }

    private data class Snap(val strokes: List<Stroke>, val color: Int, val amount: Float)
    override fun snapshot(): Any = Snap(strokes, color, amount)
    override fun restore(state: Any) {
        val s = state as Snap
        color = s.color; amount = s.amount
        requestReplay(s.strokes)
    }
}

// ---------------------------------------------------------------- Background

class BackgroundSession(base: Img, val person: FloatArray?) : Session(base) {
    override val tool = ToolId.BACKGROUND
    var mode by mutableStateOf(BgMode.BLUR)
    var amount by mutableFloatStateOf(0.8f)
    var color by mutableStateOf(0xFFFFD6E0.toInt())
    private val blurred by lazy { blurImg(base, max(6, (minSide / 35).toInt())) }

    override fun render(): Img {
        val p = person ?: return base
        return Background.apply(base, p, mode, amount, color) { blurred }
    }

    override fun snapshot(): Any = Triple(mode, amount, color)
    override fun restore(state: Any) {
        val (m, a, c) = state as Triple<*, *, *>
        mode = m as BgMode; amount = a as Float; color = c as Int
    }
}

// ---------------------------------------------------------------- Effects

class EffectsSession(base: Img) : Session(base) {
    override val tool = ToolId.EFFECTS
    var effect by mutableStateOf(Effect.GLOW)
    var amount by mutableFloatStateOf(0.5f)
    var color by mutableStateOf(0)
    override fun render(): Img = Effects.apply(base, effect, amount, color)

    override fun snapshot(): Any = Triple(effect, amount, color)
    override fun restore(state: Any) {
        val (e, a, c) = state as Triple<*, *, *>
        effect = e as Effect; amount = a as Float; color = c as Int
    }
}

// ---------------------------------------------------------------- Filters

class FilterSession(base: Img) : Session(base) {
    override val tool = ToolId.FILTERS
    var index by mutableStateOf(0)
    var amount by mutableFloatStateOf(1f)
    val small: Img by lazy { com.chucho.fixplus.core.fitWithin(base, 160) }
    override fun render(): Img = Adjust.apply(base, Filters.all[index].params.scaled(amount))

    override fun snapshot(): Any = index to amount
    override fun restore(state: Any) {
        val (i, a) = state as Pair<*, *>
        index = i as Int; amount = a as Float
    }
}

// ---------------------------------------------------------------- Adjust

enum class AdjustKnob(val label: String, val bipolar: Boolean) {
    BRIGHTNESS("Brightness", true), CONTRAST("Contrast", true), SATURATION("Saturation", true), VIBRANCE("Vibrance", true),
    WARMTH("Warmth", true), TINT("Tint", true), HIGHLIGHTS("Highlights", true), SHADOWS("Shadows", true),
    CLARITY("Clarity", false), SHARPEN("Sharpen", false), FADE("Fade", false), VIGNETTE("Vignette", false), GRAIN("Grain", false);

    fun get(p: AdjustParams): Float = when (this) {
        BRIGHTNESS -> p.brightness; CONTRAST -> p.contrast; SATURATION -> p.saturation; VIBRANCE -> p.vibrance
        WARMTH -> p.warmth; TINT -> p.tint; HIGHLIGHTS -> p.highlights; SHADOWS -> p.shadows
        CLARITY -> p.clarity; SHARPEN -> p.sharpen; FADE -> p.fade; VIGNETTE -> p.vignette; GRAIN -> p.grain
    }

    fun set(p: AdjustParams, v: Float): AdjustParams = when (this) {
        BRIGHTNESS -> p.copy(brightness = v); CONTRAST -> p.copy(contrast = v); SATURATION -> p.copy(saturation = v)
        VIBRANCE -> p.copy(vibrance = v); WARMTH -> p.copy(warmth = v); TINT -> p.copy(tint = v)
        HIGHLIGHTS -> p.copy(highlights = v); SHADOWS -> p.copy(shadows = v); CLARITY -> p.copy(clarity = v)
        SHARPEN -> p.copy(sharpen = v); FADE -> p.copy(fade = v); VIGNETTE -> p.copy(vignette = v); GRAIN -> p.copy(grain = v)
    }
}

class AdjustSession(base: Img) : Session(base) {
    override val tool = ToolId.ADJUST
    var params by mutableStateOf(AdjustParams())
    var selected by mutableStateOf(AdjustKnob.BRIGHTNESS)
    override fun render(): Img = Adjust.apply(base, params)

    override fun snapshot(): Any = params
    override fun restore(state: Any) { params = state as AdjustParams }
}

// ---------------------------------------------------------------- Text

class TextSession(base: Img) : Session(base) {
    override val tool = ToolId.TEXT
    override val acceptsTouch get() = true
    var text by mutableStateOf("Chucho ♥")
    var color by mutableStateOf(0xFFFFFFFF.toInt())
    var size by mutableFloatStateOf(0.4f)
    var bold by mutableStateOf(true)
    var shadow by mutableStateOf(true)
    var cx by mutableFloatStateOf(base.w / 2f)
    var cy by mutableFloatStateOf(base.h * 0.85f)
    private var grab: Pt? = null

    override fun render(): Img {
        drain { e ->
            when (e.kind) {
                TouchKind.DOWN -> grab = Pt(e.x - cx, e.y - cy)
                TouchKind.MOVE -> grab?.let { g -> cx = (e.x - g.x).coerceIn(0f, base.w.toFloat()); cy = (e.y - g.y).coerceIn(0f, base.h.toFloat()) }
                TouchKind.UP -> grab = null
            }
        }
        if (text.isBlank()) return base
        val bmp = ImageIO.toBitmap(base).copy(android.graphics.Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = this@TextSession.color
            textSize = minSide * (0.04f + size * 0.16f)
            typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
            if (shadow) setShadowLayer(textSize * 0.12f, 0f, textSize * 0.04f, 0x99000000.toInt())
        }
        val lines = text.split('\n')
        val lh = paint.fontSpacing
        val startY = cy - lh * (lines.size - 1) / 2f - (paint.ascent() + paint.descent()) / 2f
        lines.forEachIndexed { i, line -> canvas.drawText(line, cx, startY + i * lh, paint) }
        return ImageIO.toImg(bmp)
    }

    private data class Snap(val text: String, val color: Int, val size: Float, val bold: Boolean, val shadow: Boolean, val cx: Float, val cy: Float)
    override fun snapshot(): Any = Snap(text, color, size, bold, shadow, cx, cy)
    override fun restore(state: Any) {
        val s = state as Snap
        events.clear()
        text = s.text; color = s.color; size = s.size; bold = s.bold; shadow = s.shadow; cx = s.cx; cy = s.cy
    }
}

// ---------------------------------------------------------------- Crop & rotate

class CropSession(base: Img) : Session(base) {
    override val tool = ToolId.CROP
    override val acceptsTouch get() = true
    @Volatile var img: Img = base
        private set
    /** width / height, or 0 for the photo's own ratio. */
    var aspect by mutableFloatStateOf(0f)
    var zoom by mutableFloatStateOf(1f)
    var cx by mutableFloatStateOf(0.5f)
    var cy by mutableFloatStateOf(0.5f)
    @Volatile private var pendingRotate = 0
    @Volatile private var pendingFlip = false
    @Volatile private var pendingImg: Img? = null
    private var grab: Pt? = null

    fun rotate() { pendingRotate++ }
    fun flip() { pendingFlip = !pendingFlip }

    /** Crop rectangle (left, top, width, height) in the current image's pixels. */
    fun rect(): FloatArray {
        val i = img
        val a = if (aspect > 0f) aspect else i.w.toFloat() / i.h
        var rw: Float; var rh: Float
        if (i.w.toFloat() / i.h > a) { rh = i.h.toFloat(); rw = rh * a } else { rw = i.w.toFloat(); rh = rw / a }
        rw *= zoom; rh *= zoom
        val x = (cx * i.w - rw / 2f).coerceIn(0f, i.w - rw)
        val y = (cy * i.h - rh / 2f).coerceIn(0f, i.h - rh)
        return floatArrayOf(x, y, rw, rh)
    }

    override fun render(): Img {
        pendingImg?.let { img = it; pendingImg = null }
        var changed = false
        while (pendingRotate > 0) { img = rotate90(img); pendingRotate--; cx = 0.5f; cy = 0.5f; changed = true }
        if (pendingFlip) { img = flipH(img); pendingFlip = false; changed = true }
        if (changed) wantsCheckpoint = true
        drain { e ->
            val i = img
            when (e.kind) {
                TouchKind.DOWN -> grab = Pt(e.x / i.w - cx, e.y / i.h - cy)
                TouchKind.MOVE -> grab?.let { g -> cx = (e.x / i.w - g.x).coerceIn(0f, 1f); cy = (e.y / i.h - g.y).coerceIn(0f, 1f) }
                TouchKind.UP -> grab = null
            }
        }
        return img
    }

    override fun finish(): Img {
        render()
        val r = rect()
        val full = r[2] >= img.w - 1 && r[3] >= img.h - 1
        return if (full) img else crop(img, r[0].toInt(), r[1].toInt(), r[2].toInt(), r[3].toInt())
    }

    private data class Snap(val img: Img, val aspect: Float, val zoom: Float, val cx: Float, val cy: Float)
    override fun snapshot(): Any = Snap(img, aspect, zoom, cx, cy)
    override fun restore(state: Any) {
        val s = state as Snap
        events.clear()
        pendingImg = s.img; aspect = s.aspect; zoom = s.zoom; cx = s.cx; cy = s.cy
    }
}
