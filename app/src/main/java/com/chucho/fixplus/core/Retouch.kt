package com.chucho.fixplus.core

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object Retouch {

    /** 0..1 likelihood that a colour is skin (soft YCbCr box, works across skin tones). */
    fun skinLikelihood(c: Int): Float {
        val r = red(c).toFloat(); val g = green(c).toFloat(); val b = blue(c).toFloat()
        val y = 0.299f * r + 0.587f * g + 0.114f * b
        val cb = 128f - 0.168736f * r - 0.331264f * g + 0.5f * b
        val cr = 128f + 0.5f * r - 0.418688f * g - 0.081312f * b
        val inCb = 1f - smoothstep(0f, 12f, max(77f - cb, cb - 127f))
        val inCr = 1f - smoothstep(0f, 12f, max(133f - cr, cr - 173f))
        val bright = smoothstep(25f, 60f, y)
        return inCb * inCr * bright
    }

    /**
     * Skin mask: colour likelihood, limited to the person when a person mask exists,
     * with eyes / brows / lips cut out so they stay sharp.
     */
    fun skinMask(img: Img, person: FloatArray?, exclude: FloatArray?): FloatArray {
        val n = img.w * img.h
        val m = FloatArray(n)
        Par.rows(n) { a, z ->
            for (i in a until z) {
                var v = skinLikelihood(img.px[i])
                if (person != null) v *= smoothstep(0.2f, 0.7f, person[i])
                m[i] = v
            }
        }
        val r = max(2, min(img.w, img.h) / 200)
        val soft = softBlur(m, img.w, img.h, r)
        if (exclude != null) for (i in 0 until n) soft[i] = max(0f, soft[i] - exclude[i])
        return soft
    }

    /**
     * Edge-preserving smoothing (self-guided filter per channel) with a little fine texture added back
     * so skin looks smooth, not plastic.
     */
    fun smoothSurface(img: Img, strength: Float = 1f): Img {
        val w = img.w; val h = img.h
        val r = max(3, min(w, h) / 90)
        val eps = 0.006f * strength.coerceIn(0.3f, 2f)
        val s = if (min(w, h) > 1100) 2 else 1          // fast guided filter: solve at 1/s size
        val lw = (w + s - 1) / s; val lh = (h + s - 1) / s
        val lr = max(2, r / s)
        val coefA = Array(3) { FloatArray(lw * lh) }
        val coefB = Array(3) { FloatArray(lw * lh) }
        val low = FloatArray(lw * lh)
        val sq = FloatArray(lw * lh)
        val mean = FloatArray(lw * lh)
        val meanSq = FloatArray(lw * lh)
        val tmp = FloatArray(lw * lh)
        val inv = 1f / (255f * s * s)
        for (ch in 0..2) {
            val shift = 16 - ch * 8
            Par.rows(lh) { ya, yb ->
                for (ly in ya until yb) for (lx in 0 until lw) {
                    var acc = 0
                    for (dy in 0 until s) for (dx in 0 until s) {
                        val x = min(w - 1, lx * s + dx); val y = min(h - 1, ly * s + dy)
                        acc += (img.px[y * w + x] shr shift) and 255
                    }
                    val v = acc * inv
                    low[ly * lw + lx] = v
                    sq[ly * lw + lx] = v * v
                }
            }
            boxBlurInto(low, mean, tmp, lw, lh, lr)
            boxBlurInto(sq, meanSq, tmp, lw, lh, lr)
            val a = coefA[ch]; val b = coefB[ch]
            for (i in a.indices) {
                val v = max(0f, meanSq[i] - mean[i] * mean[i])
                a[i] = v / (v + eps)
                b[i] = (1f - a[i]) * mean[i]
            }
            boxBlurInto(a, a, tmp, lw, lh, lr)
            boxBlurInto(b, b, tmp, lw, lh, lr)
        }
        val out = Img(w, h)
        val kx = 1f / s
        Par.rows(h) { ya, yb ->
            for (y in ya until yb) {
                val fy = ((y + 0.5f) * kx - 0.5f).coerceIn(0f, (lh - 1).toFloat())
                val y0 = fy.toInt(); val y1 = min(y0 + 1, lh - 1); val ty = fy - y0
                for (x in 0 until w) {
                    val fx = ((x + 0.5f) * kx - 0.5f).coerceIn(0f, (lw - 1).toFloat())
                    val x0 = fx.toInt(); val x1 = min(x0 + 1, lw - 1); val tx = fx - x0
                    val i00 = y0 * lw + x0; val i10 = y0 * lw + x1; val i01 = y1 * lw + x0; val i11 = y1 * lw + x1
                    val w00 = (1 - tx) * (1 - ty); val w10 = tx * (1 - ty); val w01 = (1 - tx) * ty; val w11 = tx * ty
                    val i = y * w + x
                    val c = img.px[i]
                    val l = img.px[y * w + max(0, x - 1)]; val rr = img.px[y * w + min(w - 1, x + 1)]
                    val u = img.px[max(0, y - 1) * w + x]; val d = img.px[min(h - 1, y + 1) * w + x]
                    var o = 0
                    for (ch in 0..2) {
                        val shift = 16 - ch * 8
                        val v = ((c shr shift) and 255) / 255f
                        val nb = (((l shr shift) and 255) + ((rr shr shift) and 255) + ((u shr shift) and 255) + ((d shr shift) and 255) + ((c shr shift) and 255)) / (5f * 255f)
                        val a = coefA[ch]; val b = coefB[ch]
                        val av = a[i00] * w00 + a[i10] * w10 + a[i01] * w01 + a[i11] * w11
                        val bv = b[i00] * w00 + b[i10] * w10 + b[i01] * w01 + b[i11] * w11
                        val q = av * v + bv + (v - nb) * 0.35f
                        o = o or (c255(q * 255f) shl shift)
                    }
                    out.px[i] = o or (0xFF shl 24)
                }
            }
        }
        return out
    }

    /** Full-resolution reference version (kept for tests; uses much more memory). */
    fun smoothSurfaceReference(img: Img, strength: Float = 1f): Img {
        val w = img.w; val h = img.h
        val r = max(3, min(w, h) / 90)
        val eps = 0.006f * strength.coerceIn(0.3f, 2f)
        val p = planes(img)
        val outPlanes = Array(3) { ch ->
            val src = p[ch]
            val mean = boxBlur(src, w, h, r)
            val sq = FloatArray(src.size) { src[it] * src[it] }
            val meanSq = boxBlur(sq, w, h, r)
            val a = FloatArray(src.size)
            val b = FloatArray(src.size)
            Par.rows(src.size) { s0, s1 ->
                for (i in s0 until s1) {
                    val v = max(0f, meanSq[i] - mean[i] * mean[i])
                    a[i] = v / (v + eps)
                    b[i] = (1f - a[i]) * mean[i]
                }
            }
            val ma = boxBlur(a, w, h, r)
            val mb = boxBlur(b, w, h, r)
            val fine = boxBlur(src, w, h, 1)
            val q = FloatArray(src.size)
            Par.rows(src.size) { s0, s1 ->
                for (i in s0 until s1) q[i] = ma[i] * src[i] + mb[i] + (src[i] - fine[i]) * 0.35f
            }
            q
        }
        return fromPlanes(w, h, outPlanes)
    }

    /** Remove a spot: fill the disc from its surroundings, keep a hint of nearby texture. */
    fun heal(img: Img, cx: Float, cy: Float, r: Float) {
        if (r < 1.5f) return
        val ring = 24
        val rr = r * 1.35f
        val ringC = IntArray(ring)
        val ringP = Array(ring) { Pt(0f, 0f) }
        for (k in 0 until ring) {
            val a = (k * 2.0 * Math.PI / ring)
            val p = Pt(cx + rr * cos(a).toFloat(), cy + rr * sin(a).toFloat())
            ringP[k] = p
            ringC[k] = sample(img, p.x, p.y)
        }
        // texture donor: a patch beside the spot
        val donorDx = r * 2.2f
        val x0 = max(0, (cx - r).toInt()); val x1 = min(img.w - 1, (cx + r).toInt() + 1)
        val y0 = max(0, (cy - r).toInt()); val y1 = min(img.h - 1, (cy + r).toInt() + 1)
        val orig = img.copy()
        for (y in y0..y1) for (x in x0..x1) {
            val d = dist(x.toFloat(), y.toFloat(), cx, cy)
            if (d >= r) continue
            var sr = 0f; var sg = 0f; var sb = 0f; var sw = 0f
            for (k in 0 until ring) {
                val dd = ringP[k].dist(Pt(x.toFloat(), y.toFloat()))
                val wt = 1f / (dd * dd + 1f)
                sr += red(ringC[k]) * wt; sg += green(ringC[k]) * wt; sb += blue(ringC[k]) * wt; sw += wt
            }
            val donor = sample(orig, x + donorDx, y.toFloat())
            val donorBlur = sample(orig, x + donorDx + 1.5f, y + 1.5f)
            val tr = (red(donor) - red(donorBlur)) * 0.5f
            val tg = (green(donor) - green(donorBlur)) * 0.5f
            val tb = (blue(donor) - blue(donorBlur)) * 0.5f
            val fill = rgb(sr / sw + tr, sg / sw + tg, sb / sw + tb)
            val edge = smoothstep(r, r * 0.6f, d)
            val i = y * img.w + x
            img.px[i] = mix(orig.px[i], fill, edge)
        }
    }

    /** Whitened version of the whole image; only bright, low-saturation-ish areas (teeth) change much. */
    fun teethEffect(img: Img): Img {
        val out = Img(img.w, img.h)
        Par.rows(img.px.size) { a, z -> for (i in a until z) {
            val c = img.px[i]
            val l = lum(c)
            val bright = smoothstep(55f, 120f, l)
            val target = rgb(l * 1.12f + 6f, l * 1.12f + 8f, l * 1.12f + 14f)
            out.px[i] = mix(c, target, 0.75f * bright)
        } }
        return out
    }

    /** Brightened soft version for under-eye circles / glow. */
    fun lighten(img: Img, amount: Float): Img {
        val out = Img(img.w, img.h)
        Par.rows(img.px.size) { a, z -> for (i in a until z) {
            val c = img.px[i]
            out.px[i] = rgb(red(c) + (255 - red(c)) * amount, green(c) + (255 - green(c)) * amount, blue(c) + (255 - blue(c)) * amount)
        } }
        return out
    }

    /** Shift skin toward tan (v > 0) or fair (v < 0) inside mask. */
    fun skinTone(img: Img, mask: FloatArray, v: Float): Img {
        if (v == 0f) return img
        val out = Img(img.w, img.h)
        Par.rows(img.px.size) { a, z -> for (i in a until z) {
            val c = img.px[i]
            val m = mask[i] * abs(v)
            if (m <= 0.001f) { out.px[i] = c; continue }
            val t = if (v > 0) rgb(red(c) * 0.93f, green(c) * 0.82f, blue(c) * 0.68f)
            else rgb(red(c) + (255 - red(c)) * 0.25f, green(c) + (255 - green(c)) * 0.25f, blue(c) + (255 - blue(c)) * 0.22f)
            out.px[i] = mix(c, t, m)
        } }
        return out
    }

    /** Keep each pixel's lightness, take the hue/saturation of [color]. Used by lipstick, hair and eye colour. */
    /** The target colour, shaded by the pixel's own lightness so lips, hair and eyes keep their texture. */
    fun recolorPixel(c: Int, color: Int, strength: Float): Int {
        val s = lum(c) / 255f
        val f = 0.42f + 1.05f * s
        val t = rgb(red(color) * f, green(color) * f, blue(color) * f)
        return mix(c, t, strength)
    }

    fun recolor(img: Img, mask: FloatArray, color: Int, amount: Float): Img {
        val out = Img(img.w, img.h)
        Par.rows(img.px.size) { a, z ->
            for (i in a until z) {
                val m = mask[i] * amount
                out.px[i] = if (m <= 0.001f) img.px[i] else recolorPixel(img.px[i], color, m)
            }
        }
        return out
    }
}
