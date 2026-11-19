package com.chucho.fixplus.core

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Backward displacement field: output pixel p shows source pixel p + d(p).
 * Every reshape tool composes local warps into this field and the image is always re-rendered
 * from the untouched source, so repeated edits never blur the photo.
 */
class WarpField(val w: Int, val h: Int) {
    val dx = FloatArray(w * h)
    val dy = FloatArray(w * h)

    fun clear() { dx.fill(0f); dy.fill(0f) }

    fun isIdentity(): Boolean {
        for (i in dx.indices) if (dx[i] != 0f || dy[i] != 0f) return false
        return true
    }

    fun interface Displace {
        /** Write the local backward offset for output point (x, y) into out[0..1]; return false to skip. */
        fun at(x: Float, y: Float, out: FloatArray): Boolean
    }

    /**
     * Compose a local warp o(p) over the box with the existing field: d'(p) = o(p) + d(p + o(p)).
     * margin must cover the largest |o|.
     */
    fun compose(left: Float, top: Float, right: Float, bottom: Float, margin: Float, f: Displace) {
        val x0 = max(0, floor(left).toInt())
        val y0 = max(0, floor(top).toInt())
        val x1 = min(w - 1, ceil(right).toInt())
        val y1 = min(h - 1, ceil(bottom).toInt())
        if (x0 > x1 || y0 > y1) return
        val m = ceil(margin).toInt() + 2
        val bx0 = max(0, x0 - m); val by0 = max(0, y0 - m)
        val bx1 = min(w - 1, x1 + m); val by1 = min(h - 1, y1 + m)
        val bw = bx1 - bx0 + 1
        val bh = by1 - by0 + 1
        val odx = FloatArray(bw * bh)
        val ody = FloatArray(bw * bh)
        for (yy in 0 until bh) {
            System.arraycopy(dx, (by0 + yy) * w + bx0, odx, yy * bw, bw)
            System.arraycopy(dy, (by0 + yy) * w + bx0, ody, yy * bw, bw)
        }
        Par.rows(y1 - y0 + 1) { ra, rb ->
        val o = FloatArray(2)
        for (y in y0 + ra until y0 + rb) {
            for (x in x0..x1) {
                o[0] = 0f; o[1] = 0f
                if (!f.at(x.toFloat(), y.toFloat(), o)) continue
                if (o[0] == 0f && o[1] == 0f) continue
                val qx = (x + o[0]).coerceIn(bx0.toFloat(), bx1.toFloat()) - bx0
                val qy = (y + o[1]).coerceIn(by0.toFloat(), by1.toFloat()) - by0
                val ix = min(floor(qx).toInt(), bw - 1)
                val iy = min(floor(qy).toInt(), bh - 1)
                val jx = min(ix + 1, bw - 1)
                val jy = min(iy + 1, bh - 1)
                val fx = qx - ix
                val fy = qy - iy
                val a = iy * bw; val b = jy * bw
                val sdx = (odx[a + ix] * (1 - fx) + odx[a + jx] * fx) * (1 - fy) + (odx[b + ix] * (1 - fx) + odx[b + jx] * fx) * fy
                val sdy = (ody[a + ix] * (1 - fx) + ody[a + jx] * fx) * (1 - fy) + (ody[b + ix] * (1 - fx) + ody[b + jx] * fx) * fy
                val i = y * w + x
                dx[i] = o[0] + sdx
                dy[i] = o[1] + sdy
            }
        }
        }
    }

    fun render(src: Img): Img {
        require(src.w == w && src.h == h)
        val out = Img(w, h)
        Par.rows(h) { ya, yb ->
            for (y in ya until yb) {
                val row = y * w
                for (x in 0 until w) {
                    val i = row + x
                    val ddx = dx[i]; val ddy = dy[i]
                    out.px[i] = if (ddx == 0f && ddy == 0f) src.px[i] else sample(src, x + ddx, y + ddy)
                }
            }
        }
        return out
    }
}

/** Smooth falloff: 1 at the centre, 0 at t² = 1. */
@Suppress("NOTHING_TO_INLINE")
inline fun falloff(t2: Float): Float = if (t2 >= 1f) 0f else (1f - t2).let { it * it }

/** Move the content around (cx, cy) by (vx, vy). */
fun WarpField.translate(cx: Float, cy: Float, r: Float, vx: Float, vy: Float) {
    if (r <= 1f || (vx == 0f && vy == 0f)) return
    val inv = 1f / (r * r)
    compose(cx - r, cy - r, cx + r, cy + r, max(kotlin.math.abs(vx), kotlin.math.abs(vy))) { x, y, o ->
        val ddx = x - cx; val ddy = y - cy
        val wt = falloff((ddx * ddx + ddy * ddy) * inv)
        if (wt <= 0f) false else { o[0] = -vx * wt; o[1] = -vy * wt; true }
    }
}

/** Enlarge (k > 0) or shrink (k < 0) the content around (cx, cy). |k| up to ~0.6. */
fun WarpField.scaleAt(cx: Float, cy: Float, r: Float, k: Float) {
    if (r <= 1f || k == 0f) return
    val kk = k.coerceIn(-0.8f, 0.8f)
    val inv = 1f / (r * r)
    compose(cx - r, cy - r, cx + r, cy + r, r) { x, y, o ->
        val ddx = x - cx; val ddy = y - cy
        val wt = falloff((ddx * ddx + ddy * ddy) * inv)
        if (wt <= 0f) false else { o[0] = -ddx * kk * wt; o[1] = -ddy * kk * wt; true }
    }
}

/** Squeeze horizontally toward the vertical axis through cx inside an ellipse; k > 0 slimmer, k < 0 wider. */
fun WarpField.squeezeX(cx: Float, cy: Float, rx: Float, ry: Float, k: Float) {
    if (rx <= 1f || ry <= 1f || k == 0f) return
    val kk = k.coerceIn(-0.6f, 0.6f)
    compose(cx - rx, cy - ry, cx + rx, cy + ry, rx * kotlin.math.abs(kk) + 2) { x, y, o ->
        val nx = (x - cx) / rx; val ny = (y - cy) / ry
        val wt = falloff(nx * nx + ny * ny)
        if (wt <= 0f) false else { o[0] = (x - cx) * kk * wt; o[1] = 0f; true }
    }
}

/** Squeeze toward a line segment (an arm or a leg); k > 0 slimmer. */
fun WarpField.squeezeSegment(a: Pt, b: Pt, r: Float, k: Float) {
    if (r <= 1f || k == 0f) return
    val kk = k.coerceIn(-0.6f, 0.6f)
    val vx = b.x - a.x; val vy = b.y - a.y
    val len2 = vx * vx + vy * vy
    if (len2 < 1f) return
    val l = min(a.x, b.x) - r; val t = min(a.y, b.y) - r
    val rr = max(a.x, b.x) + r; val bb = max(a.y, b.y) + r
    val inv = 1f / (r * r)
    compose(l, t, rr, bb, r * kotlin.math.abs(kk) + 2) { x, y, o ->
        val u = (((x - a.x) * vx + (y - a.y) * vy) / len2)
        val uc = u.coerceIn(0f, 1f)
        val px = a.x + vx * uc; val py = a.y + vy * uc
        val ddx = x - px; val ddy = y - py
        val wt = falloff((ddx * ddx + ddy * ddy) * inv) * (min(uc, 1f - uc) * 5f).coerceIn(0f, 1f)
        if (wt <= 0f) false else { o[0] = ddx * kk * wt; o[1] = ddy * kk * wt; true }
    }
}

/** Liquify push from a to b. */
fun WarpField.push(a: Pt, b: Pt, r: Float, strength: Float) {
    translate(b.x, b.y, r, (b.x - a.x) * strength, (b.y - a.y) * strength)
}

/** Restore brush: fade the displacement back toward zero. */
fun WarpField.restore(cx: Float, cy: Float, r: Float, amount: Float) {
    val x0 = max(0, floor(cx - r).toInt()); val x1 = min(w - 1, ceil(cx + r).toInt())
    val y0 = max(0, floor(cy - r).toInt()); val y1 = min(h - 1, ceil(cy + r).toInt())
    val inv = 1f / (r * r)
    for (y in y0..y1) for (x in x0..x1) {
        val ddx = x - cx; val ddy = y - cy
        val wt = falloff((ddx * ddx + ddy * ddy) * inv) * amount
        if (wt <= 0f) continue
        val i = y * w + x
        dx[i] *= 1f - wt; dy[i] *= 1f - wt
    }
}

/** Stretch the horizontal band [top, bottom) by factor; the image gets taller (or shorter). */
fun stretchBand(src: Img, top: Int, bottom: Int, factor: Float): Img {
    val t = top.coerceIn(0, src.h - 1)
    val b = bottom.coerceIn(t + 1, src.h)
    val bandH = b - t
    val newBand = max(1, (bandH * factor).toInt())
    val newH = src.h - bandH + newBand
    val out = Img(src.w, newH)
    for (y in 0 until newH) {
        val sy: Float = when {
            y < t -> y.toFloat()
            y < t + newBand -> t + (y - t + 0.5f) * bandH / newBand - 0.5f
            else -> (y - newBand + bandH).toFloat()
        }
        val y0 = floor(sy).toInt().coerceIn(0, src.h - 1)
        val y1 = (y0 + 1).coerceAtMost(src.h - 1)
        val f = (sy - y0).coerceIn(0f, 1f)
        val row = y * src.w
        if (f < 0.001f) {
            System.arraycopy(src.px, y0 * src.w, out.px, row, src.w)
        } else {
            for (x in 0 until src.w) out.px[row + x] = mix(src.px[y0 * src.w + x], src.px[y1 * src.w + x], f)
        }
    }
    return out
}

fun dist(ax: Float, ay: Float, bx: Float, by: Float) = sqrt((ax - bx) * (ax - bx) + (ay - by) * (ay - by))
