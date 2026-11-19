package com.chucho.fixplus.core

import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Full-image alpha mask helpers (values 0..1, one per pixel). */
object Masks {

    /** Order points around their centroid so scattered contour points form a clean outline. */
    fun outline(pts: List<Pt>): List<Pt> {
        if (pts.size < 3) return pts
        val c = centroid(pts)
        return pts.sortedBy { atan2((it.y - c.y).toDouble(), (it.x - c.x).toDouble()) }
    }

    /** Grow a polygon away from its centroid by factor (1.2 = 20% bigger). */
    fun grow(pts: List<Pt>, factor: Float): List<Pt> {
        if (pts.isEmpty()) return pts
        val c = centroid(pts)
        return pts.map { Pt(c.x + (it.x - c.x) * factor, c.y + (it.y - c.y) * factor) }
    }

    /** Fill polygon into mask (max-combined), then feather by radius. */
    fun fillPolygon(mask: FloatArray, w: Int, h: Int, poly: List<Pt>, feather: Int, value: Float = 1f) {
        if (poly.size < 3) return
        val bb = bounds(poly)
        val pad = feather * 2 + 2
        val x0 = max(0, floor(bb.left).toInt() - pad)
        val y0 = max(0, floor(bb.top).toInt() - pad)
        val x1 = min(w - 1, ceil(bb.right).toInt() + pad)
        val y1 = min(h - 1, ceil(bb.bottom).toInt() + pad)
        if (x0 >= x1 || y0 >= y1) return
        val rw = x1 - x0 + 1
        val rh = y1 - y0 + 1
        val local = FloatArray(rw * rh)
        val xs = FloatArray(poly.size)
        for (yy in 0 until rh) {
            val sy = y0 + yy + 0.5f
            var n = 0
            for (i in poly.indices) {
                val a = poly[i]
                val b = poly[(i + 1) % poly.size]
                if ((a.y <= sy && b.y > sy) || (b.y <= sy && a.y > sy)) {
                    xs[n++] = a.x + (sy - a.y) / (b.y - a.y) * (b.x - a.x)
                }
            }
            if (n < 2) continue
            java.util.Arrays.sort(xs, 0, n)
            var k = 0
            while (k + 1 < n) {
                val from = max(0, ceil(xs[k] - 0.5f - x0).toInt())
                val to = min(rw - 1, floor(xs[k + 1] - 0.5f - x0).toInt())
                for (x in from..to) local[yy * rw + x] = value
                k += 2
            }
        }
        val soft = if (feather > 0) softBlur(local, rw, rh, feather) else local
        for (yy in 0 until rh) for (xx in 0 until rw) {
            val v = soft[yy * rw + xx]
            if (v <= 0f) continue
            val i = (y0 + yy) * w + x0 + xx
            if (v > mask[i]) mask[i] = v
        }
    }

    /** Soft ellipse (max-combined). */
    fun fillEllipse(mask: FloatArray, w: Int, h: Int, cx: Float, cy: Float, rx: Float, ry: Float, value: Float = 1f) {
        val x0 = max(0, floor(cx - rx).toInt()); val x1 = min(w - 1, ceil(cx + rx).toInt())
        val y0 = max(0, floor(cy - ry).toInt()); val y1 = min(h - 1, ceil(cy + ry).toInt())
        for (y in y0..y1) for (x in x0..x1) {
            val nx = (x - cx) / rx; val ny = (y - cy) / ry
            val t2 = nx * nx + ny * ny
            if (t2 >= 1f) continue
            val v = (1f - t2).let { smoothstep(0f, 1f, it) } * value
            val i = y * w + x
            if (v > mask[i]) mask[i] = v
        }
    }

    /** Subtract another mask (a - b, floored at 0). */
    fun subtract(a: FloatArray, b: FloatArray) {
        for (i in a.indices) a[i] = max(0f, a[i] - b[i])
    }

    /** Paint a soft round dab; erase = true lowers the mask instead. */
    fun dab(mask: FloatArray, w: Int, h: Int, cx: Float, cy: Float, r: Float, hardness: Float, erase: Boolean) {
        val x0 = max(0, floor(cx - r).toInt()); val x1 = min(w - 1, ceil(cx + r).toInt())
        val y0 = max(0, floor(cy - r).toInt()); val y1 = min(h - 1, ceil(cy + r).toInt())
        val inv = 1f / (r * r)
        for (y in y0..y1) for (x in x0..x1) {
            val ddx = x - cx; val ddy = y - cy
            val t2 = (ddx * ddx + ddy * ddy) * inv
            if (t2 >= 1f) continue
            val v = smoothstep(0f, 1f - hardness * 0.8f, 1f - t2)
            val i = y * w + x
            mask[i] = if (erase) min(mask[i], 1f - v) else max(mask[i], v)
        }
    }

    /** Dabs along a stroke so fast finger moves leave no gaps. */
    fun stroke(mask: FloatArray, w: Int, h: Int, a: Pt, b: Pt, r: Float, hardness: Float, erase: Boolean) {
        val d = a.dist(b)
        val step = max(1f, r * 0.3f)
        val n = max(1, ceil(d / step).toInt())
        for (i in 1..n) {
            val p = lerpPt(a, b, i / n.toFloat())
            dab(mask, w, h, p.x, p.y, r, hardness, erase)
        }
    }

    /** Upscale a low-res mask to w × h (bilinear). */
    fun upscale(src: FloatArray, sw: Int, sh: Int, w: Int, h: Int): FloatArray {
        val out = FloatArray(w * h)
        val kx = sw.toFloat() / w; val ky = sh.toFloat() / h
        for (y in 0 until h) {
            val fy = ((y + 0.5f) * ky - 0.5f).coerceIn(0f, (sh - 1).toFloat())
            val y0 = floor(fy).toInt(); val y1 = min(y0 + 1, sh - 1); val ty = fy - y0
            for (x in 0 until w) {
                val fx = ((x + 0.5f) * kx - 0.5f).coerceIn(0f, (sw - 1).toFloat())
                val x0 = floor(fx).toInt(); val x1 = min(x0 + 1, sw - 1); val tx = fx - x0
                val a = src[y0 * sw + x0] * (1 - tx) + src[y0 * sw + x1] * tx
                val b = src[y1 * sw + x0] * (1 - tx) + src[y1 * sw + x1] * tx
                out[y * w + x] = a * (1 - ty) + b * ty
            }
        }
        return out
    }
}
