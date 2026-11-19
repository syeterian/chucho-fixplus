package com.chucho.fixplus.core

import kotlin.math.abs
import kotlin.math.max

/** Face landmarks in image pixels (from ML Kit contours, but plain data here). */
data class FaceLm(
    val face: List<Pt>,
    val leftEye: List<Pt>,
    val rightEye: List<Pt>,
    val leftBrow: List<Pt>,
    val rightBrow: List<Pt>,
    val upperLipTop: List<Pt>,
    val upperLipBottom: List<Pt>,
    val lowerLipTop: List<Pt>,
    val lowerLipBottom: List<Pt>,
    val noseBridge: List<Pt>,
    val noseBottom: List<Pt>,
) {
    val box: Box get() = bounds(face)
    val center: Pt get() = centroid(face)
    val width get() = box.width
    val height get() = box.height
    val lipsOuter: List<Pt> get() = Masks.outline(upperLipTop + lowerLipBottom)
    val mouthInner: List<Pt> get() = Masks.outline(upperLipBottom + lowerLipTop)
    val mouthCenter: Pt get() = centroid(upperLipTop + lowerLipBottom)
    val mouthWidth: Float get() = bounds(upperLipTop + lowerLipBottom).width
    val mouthCorners: Pair<Pt, Pt>
        get() {
            val all = upperLipTop + lowerLipBottom
            return all.minBy { it.x } to all.maxBy { it.x }
        }
    val noseTip: Pt get() = if (noseBottom.isNotEmpty()) centroid(noseBottom) else noseBridge.lastOrNull() ?: center
    val noseWidth: Float get() = if (noseBottom.size >= 2) bounds(noseBottom).width else width * 0.25f

    fun eyes(): List<List<Pt>> = listOf(leftEye, rightEye).filter { it.size >= 3 }

    /** Mask of features that must stay crisp during smoothing. */
    fun featureMask(w: Int, h: Int): FloatArray {
        val m = FloatArray(w * h)
        val f = max(2, (width / 60).toInt())
        for (e in eyes()) Masks.fillPolygon(m, w, h, Masks.grow(Masks.outline(e), 1.35f), f)
        for (b in listOf(leftBrow, rightBrow)) if (b.size >= 3) Masks.fillPolygon(m, w, h, Masks.grow(Masks.outline(b), 1.25f), f)
        if (upperLipTop.isNotEmpty() && lowerLipBottom.isNotEmpty()) Masks.fillPolygon(m, w, h, Masks.grow(lipsOuter, 1.1f), f)
        return m
    }
}

/** Body landmarks in image pixels; any may be missing. */
data class PoseLm(
    val nose: Pt?,
    val lShoulder: Pt?, val rShoulder: Pt?,
    val lElbow: Pt?, val rElbow: Pt?,
    val lWrist: Pt?, val rWrist: Pt?,
    val lHip: Pt?, val rHip: Pt?,
    val lKnee: Pt?, val rKnee: Pt?,
    val lAnkle: Pt?, val rAnkle: Pt?,
) {
    val hasTorso get() = lShoulder != null && rShoulder != null && lHip != null && rHip != null
}

enum class FaceKnob(val label: String, val bipolar: Boolean = true) {
    SLIM("Face slim"), VJAW("V-line"), CHEEKS("Cheekbones"), CHIN("Chin"), FOREHEAD("Forehead"), HEAD("Head size"),
    EYES("Eyes"), EYE_GAP("Eye distance"), NOSE("Nose width"), NOSE_LIFT("Nose lift"), LIPS("Lips"), SMILE("Smile"),
}

enum class BodyKnob(val label: String) {
    SLIM("Slim"), WAIST("Waist"), HIPS("Hips"), BUST("Bust"), SHOULDERS("Shoulders"), ARMS("Arms"), LEGS_SLIM("Thighs"), LEGS("Longer legs"),
}

object FaceShape {
    /** Values are -1..1. Builds the warp for one face. */
    fun build(field: WarpField, f: FaceLm, v: Map<FaceKnob, Float>) {
        val c = f.center
        val fw = f.width
        val fh = f.height
        if (fw < 8f || fh < 8f) return
        fun k(knob: FaceKnob) = v[knob] ?: 0f

        k(FaceKnob.HEAD).takeIf { it != 0f }?.let { field.scaleAt(c.x, c.y - fh * 0.05f, max(fw, fh) * 0.95f, it * 0.16f) }

        k(FaceKnob.SLIM).takeIf { it != 0f }?.let { s ->
            for (p in f.face) {
                if (p.y < c.y - fh * 0.12f) continue
                field.translate(p.x, p.y, fw * 0.24f, (c.x - p.x) * 0.10f * s, 0f)
            }
        }
        k(FaceKnob.VJAW).takeIf { it != 0f }?.let { s ->
            for (p in f.face) {
                if (p.y < c.y + fh * 0.12f) continue
                val side = (c.x - p.x) / (fw / 2f)
                if (abs(side) < 0.15f) continue
                field.translate(p.x, p.y, fw * 0.2f, (c.x - p.x) * 0.13f * s, -fh * 0.02f * s * abs(side))
            }
        }
        k(FaceKnob.CHEEKS).takeIf { it != 0f }?.let { s ->
            for (p in f.face) {
                if (abs(p.y - (c.y - fh * 0.02f)) > fh * 0.12f) continue
                field.translate(p.x, p.y, fw * 0.2f, (c.x - p.x) * 0.08f * s, 0f)
            }
        }
        k(FaceKnob.CHIN).takeIf { it != 0f }?.let { s ->
            val chin = f.face.maxBy { it.y }
            field.translate(chin.x, chin.y, fw * 0.32f, 0f, fh * 0.07f * s)
        }
        k(FaceKnob.FOREHEAD).takeIf { it != 0f }?.let { s ->
            val top = f.face.minBy { it.y }
            field.translate(top.x, top.y, fw * 0.45f, 0f, -fh * 0.06f * s)
        }
        k(FaceKnob.EYES).takeIf { it != 0f }?.let { s ->
            for (e in f.eyes()) {
                val b = bounds(e)
                val ec = centroid(e)
                field.scaleAt(ec.x, ec.y, b.width * 1.15f, s * 0.22f)
            }
        }
        k(FaceKnob.EYE_GAP).takeIf { it != 0f }?.let { s ->
            for (e in f.eyes()) {
                val ec = centroid(e)
                val dir = if (ec.x < c.x) -1f else 1f
                field.translate(ec.x, ec.y, bounds(e).width * 1.2f, dir * fw * 0.025f * s, 0f)
            }
        }
        k(FaceKnob.NOSE).takeIf { it != 0f }?.let { s ->
            val t = f.noseTip
            val nw = f.noseWidth
            field.squeezeX(t.x, t.y - nw * 0.25f, nw * 1.0f, nw * 1.1f, s * 0.28f)
        }
        k(FaceKnob.NOSE_LIFT).takeIf { it != 0f }?.let { s ->
            val t = f.noseTip
            field.translate(t.x, t.y, f.noseWidth * 0.9f, 0f, -fh * 0.025f * s)
        }
        if (f.upperLipTop.isNotEmpty() && f.lowerLipBottom.isNotEmpty()) {
            k(FaceKnob.LIPS).takeIf { it != 0f }?.let { s ->
                val m = f.mouthCenter
                field.scaleAt(m.x, m.y, f.mouthWidth * 0.75f, s * 0.2f)
            }
            k(FaceKnob.SMILE).takeIf { it != 0f }?.let { s ->
                val (a, b) = f.mouthCorners
                val r = f.mouthWidth * 0.3f
                field.translate(a.x, a.y, r, -fw * 0.006f * s, -fh * 0.022f * s)
                field.translate(b.x, b.y, r, fw * 0.006f * s, -fh * 0.022f * s)
            }
        }
    }
}

object BodyShape {
    /** Returns the (top, bottom) band to stretch for longer legs, or null. Values -1..1. */
    fun build(field: WarpField, p: PoseLm, v: Map<BodyKnob, Float>): Pair<Int, Int>? {
        fun k(knob: BodyKnob) = v[knob] ?: 0f
        val ls = p.lShoulder; val rs = p.rShoulder; val lh = p.lHip; val rh = p.rHip
        if (ls == null || rs == null || lh == null || rh == null) return null
        val sMid = lerpPt(ls, rs, 0.5f)
        val hMid = lerpPt(lh, rh, 0.5f)
        val shoulderW = max(10f, abs(ls.x - rs.x))
        val hipW = max(10f, abs(lh.x - rh.x))
        val torsoH = max(10f, hMid.y - sMid.y)
        val bodyW = max(shoulderW, hipW * 1.3f)
        val feetY = listOfNotNull(p.lAnkle, p.rAnkle).maxOfOrNull { it.y } ?: (hMid.y + torsoH * 1.6f)
        val cx = (sMid.x + hMid.x) / 2f

        k(BodyKnob.SLIM).takeIf { it != 0f }?.let { s ->
            val top = sMid.y - torsoH * 0.1f
            field.squeezeX(cx, (top + feetY) / 2f, bodyW * 1.25f, (feetY - top) / 2f * 1.15f, s * 0.12f)
        }
        k(BodyKnob.WAIST).takeIf { it != 0f }?.let { s ->
            val wy = sMid.y + torsoH * 0.68f
            val wx = lerpPt(sMid, hMid, 0.68f).x
            field.squeezeX(wx, wy, bodyW * 0.95f, torsoH * 0.38f, s * 0.24f)
        }
        k(BodyKnob.HIPS).takeIf { it != 0f }?.let { s ->
            field.squeezeX(hMid.x, hMid.y + torsoH * 0.08f, hipW * 1.5f, torsoH * 0.4f, -s * 0.2f)
        }
        k(BodyKnob.BUST).takeIf { it != 0f }?.let { s ->
            val by = sMid.y + torsoH * 0.3f
            val off = shoulderW * 0.22f
            val r = shoulderW * 0.3f
            field.scaleAt(sMid.x - off, by, r, s * 0.22f)
            field.scaleAt(sMid.x + off, by, r, s * 0.22f)
        }
        k(BodyKnob.SHOULDERS).takeIf { it != 0f }?.let { s ->
            field.translate(ls.x, ls.y, shoulderW * 0.35f, (sMid.x - ls.x) * 0.12f * s, 0f)
            field.translate(rs.x, rs.y, shoulderW * 0.35f, (sMid.x - rs.x) * 0.12f * s, 0f)
        }
        k(BodyKnob.ARMS).takeIf { it != 0f }?.let { s ->
            val r = shoulderW * 0.2f
            p.lElbow?.let { e -> field.squeezeSegment(ls, e, r, s * 0.3f); p.lWrist?.let { field.squeezeSegment(e, it, r * 0.8f, s * 0.25f) } }
            p.rElbow?.let { e -> field.squeezeSegment(rs, e, r, s * 0.3f); p.rWrist?.let { field.squeezeSegment(e, it, r * 0.8f, s * 0.25f) } }
        }
        k(BodyKnob.LEGS_SLIM).takeIf { it != 0f }?.let { s ->
            val r = hipW * 0.55f
            p.lKnee?.let { field.squeezeSegment(lh, it, r, s * 0.25f) }
            p.rKnee?.let { field.squeezeSegment(rh, it, r, s * 0.25f) }
        }
        val legs = k(BodyKnob.LEGS)
        if (legs != 0f) {
            val top = (hMid.y + torsoH * 0.15f).toInt()
            val bottom = (feetY - torsoH * 0.05f).toInt()
            if (bottom - top > 10) return top to bottom
        }
        return null
    }
}
