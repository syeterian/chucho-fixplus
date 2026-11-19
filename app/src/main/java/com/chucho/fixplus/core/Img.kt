package com.chucho.fixplus.core

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** A plain ARGB image, independent of Android so the engine can be unit-tested on the JVM. */
class Img(val w: Int, val h: Int, val px: IntArray = IntArray(w * h)) {
    init {
        require(w > 0 && h > 0) { "empty image" }
        require(px.size == w * h) { "pixel count mismatch" }
    }

    fun copy() = Img(w, h, px.copyOf())
}

data class Pt(val x: Float, val y: Float) {
    operator fun plus(o: Pt) = Pt(x + o.x, y + o.y)
    operator fun minus(o: Pt) = Pt(x - o.x, y - o.y)
    operator fun times(k: Float) = Pt(x * k, y * k)
    fun dist(o: Pt): Float = kotlin.math.hypot((x - o.x).toDouble(), (y - o.y).toDouble()).toFloat()
}

fun lerpPt(a: Pt, b: Pt, t: Float) = Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

fun centroid(pts: List<Pt>): Pt {
    var sx = 0f
    var sy = 0f
    for (p in pts) { sx += p.x; sy += p.y }
    return Pt(sx / pts.size, sy / pts.size)
}

data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val center get() = Pt((left + right) / 2f, (top + bottom) / 2f)
}

fun bounds(pts: List<Pt>): Box {
    var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
    for (p in pts) { l = min(l, p.x); t = min(t, p.y); r = max(r, p.x); b = max(b, p.y) }
    return Box(l, t, r, b)
}

@Suppress("NOTHING_TO_INLINE")
inline fun red(c: Int) = (c shr 16) and 255
@Suppress("NOTHING_TO_INLINE")
inline fun green(c: Int) = (c shr 8) and 255
@Suppress("NOTHING_TO_INLINE")
inline fun blue(c: Int) = c and 255

@Suppress("NOTHING_TO_INLINE")
inline fun c255(v: Float): Int = if (v <= 0f) 0 else if (v >= 255f) 255 else (v + 0.5f).toInt()

@Suppress("NOTHING_TO_INLINE")
inline fun rgb(r: Float, g: Float, b: Float): Int =
    (0xFF shl 24) or (c255(r) shl 16) or (c255(g) shl 8) or c255(b)

@Suppress("NOTHING_TO_INLINE")
inline fun rgbI(r: Int, g: Int, b: Int): Int =
    (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

@Suppress("NOTHING_TO_INLINE")
inline fun lum(c: Int): Float = 0.299f * red(c) + 0.587f * green(c) + 0.114f * blue(c)

fun smoothstep(e0: Float, e1: Float, x: Float): Float {
    val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** Mix two colours, t = 0 → a, t = 1 → b. */
fun mix(a: Int, b: Int, t: Float): Int {
    if (t <= 0f) return a
    if (t >= 1f) return b
    val s = 1f - t
    return rgb(red(a) * s + red(b) * t, green(a) * s + green(b) * t, blue(a) * s + blue(b) * t)
}

/** Bilinear sample with edge clamping. */
fun sample(img: Img, x: Float, y: Float): Int {
    val maxX = img.w - 1
    val maxY = img.h - 1
    val cx = x.coerceIn(0f, maxX.toFloat())
    val cy = y.coerceIn(0f, maxY.toFloat())
    val x0 = floor(cx).toInt()
    val y0 = floor(cy).toInt()
    val x1 = min(x0 + 1, maxX)
    val y1 = min(y0 + 1, maxY)
    val fx = cx - x0
    val fy = cy - y0
    val p = img.px
    val c00 = p[y0 * img.w + x0]
    val c10 = p[y0 * img.w + x1]
    val c01 = p[y1 * img.w + x0]
    val c11 = p[y1 * img.w + x1]
    if (fx == 0f && fy == 0f) return c00
    val w00 = (1 - fx) * (1 - fy)
    val w10 = fx * (1 - fy)
    val w01 = (1 - fx) * fy
    val w11 = fx * fy
    return rgb(
        red(c00) * w00 + red(c10) * w10 + red(c01) * w01 + red(c11) * w11,
        green(c00) * w00 + green(c10) * w10 + green(c01) * w01 + green(c11) * w11,
        blue(c00) * w00 + blue(c10) * w10 + blue(c01) * w01 + blue(c11) * w11,
    )
}

/** Resize with bilinear filtering (good enough for previews and thumbnails). */
fun resize(img: Img, nw: Int, nh: Int): Img {
    val out = Img(max(1, nw), max(1, nh))
    val sx = img.w.toFloat() / out.w
    val sy = img.h.toFloat() / out.h
    Par.rows(out.h) { ya, yb -> for (y in ya until yb) {
        val fy = (y + 0.5f) * sy - 0.5f
        for (x in 0 until out.w) {
            out.px[y * out.w + x] = sample(img, (x + 0.5f) * sx - 0.5f, fy)
        }
    } }
    return out
}

fun fitWithin(img: Img, maxSide: Int): Img {
    val m = max(img.w, img.h)
    if (m <= maxSide) return img
    val k = maxSide.toFloat() / m
    return resize(img, (img.w * k).toInt(), (img.h * k).toInt())
}

/** Separable box blur on a single float plane, radius r, edges clamped. O(n) regardless of radius. */
fun boxBlur(src: FloatArray, w: Int, h: Int, r: Int): FloatArray {
    if (r <= 0) return src.copyOf()
    val out = FloatArray(w * h)
    boxBlurInto(src, out, FloatArray(w * h), w, h, r)
    return out
}

/** Box blur from src into out using tmp as scratch (src and out may be the same array). */
fun boxBlurInto(src: FloatArray, out: FloatArray, tmp: FloatArray, w: Int, h: Int, r: Int) {
    if (r <= 0) { if (out !== src) System.arraycopy(src, 0, out, 0, src.size); return }
    val norm = 1f / (2 * r + 1)
    Par.rows(h) { ya, yb -> for (y in ya until yb) {
        val row = y * w
        var acc = 0f
        for (k in -r..r) acc += src[row + k.coerceIn(0, w - 1)]
        for (x in 0 until w) {
            tmp[row + x] = acc * norm
            val add = (x + r + 1).coerceAtMost(w - 1)
            val sub = (x - r).coerceAtLeast(0)
            acc += src[row + add] - src[row + sub]
        }
    } }
    Par.rows(w) { xa, xb -> for (x in xa until xb) {
        var acc = 0f
        for (k in -r..r) acc += tmp[k.coerceIn(0, h - 1) * w + x]
        for (y in 0 until h) {
            out[y * w + x] = acc * norm
            val add = (y + r + 1).coerceAtMost(h - 1)
            val sub = (y - r).coerceAtLeast(0)
            acc += tmp[add * w + x] - tmp[sub * w + x]
        }
    } }
}

/** Three box passes ≈ Gaussian, in place (tmp is scratch of the same size). */
fun softBlurInPlace(buf: FloatArray, tmp: FloatArray, w: Int, h: Int, r: Int) {
    if (r <= 0) return
    val r1 = max(1, r / 2)
    repeat(3) { boxBlurInto(buf, buf, tmp, w, h, r1) }
}

/** Three box passes ≈ Gaussian. */
fun softBlur(src: FloatArray, w: Int, h: Int, r: Int): FloatArray {
    val out = src.copyOf()
    softBlurInPlace(out, FloatArray(src.size), w, h, r)
    return out
}

/** One colour channel (0 = red, 1 = green, 2 = blue) as 0..1 floats. */
fun channel(img: Img, ch: Int, out: FloatArray) {
    val shift = 16 - ch * 8
    val inv = 1f / 255f
    Par.rows(out.size) { a, z -> for (i in a until z) out[i] = ((img.px[i] shr shift) and 255) * inv }
}

/** Write a 0..1 channel back into an image in place. */
fun writeChannel(img: Img, ch: Int, v: FloatArray) {
    val shift = 16 - ch * 8
    val keep = (255 shl shift).inv()
    Par.rows(v.size) { a, z -> for (i in a until z) img.px[i] = (img.px[i] and keep) or (c255(v[i] * 255f) shl shift) }
}

/** Split into 0..1 float planes. */
fun planes(img: Img): Array<FloatArray> {
    val n = img.w * img.h
    val r = FloatArray(n); val g = FloatArray(n); val b = FloatArray(n)
    val inv = 1f / 255f
    Par.rows(n) { a, z -> for (i in a until z) {
        val c = img.px[i]
        r[i] = red(c) * inv; g[i] = green(c) * inv; b[i] = blue(c) * inv
    } }
    return arrayOf(r, g, b)
}

fun fromPlanes(w: Int, h: Int, p: Array<FloatArray>): Img {
    val out = Img(w, h)
    Par.rows(w * h) { a, z -> for (i in a until z) out.px[i] = rgb(p[0][i] * 255f, p[1][i] * 255f, p[2][i] * 255f) }
    return out
}

/** Blurred copy, one channel at a time so only three float buffers are alive at once. */
fun blurImg(img: Img, r: Int): Img {
    val out = img.copy()
    val buf = FloatArray(img.w * img.h)
    val tmp = FloatArray(img.w * img.h)
    for (ch in 0..2) {
        channel(img, ch, buf)
        softBlurInPlace(buf, tmp, img.w, img.h, r)
        writeChannel(out, ch, buf)
    }
    return out
}

/** out = mix(base, effect, mask[i] * amount). Mask may be null (= 1 everywhere). */
fun blendMask(base: Img, effect: Img, mask: FloatArray?, amount: Float): Img {
    val out = Img(base.w, base.h)
    Par.rows(out.px.size) { a, z -> for (i in a until z) {
        val m = (mask?.get(i) ?: 1f) * amount
        out.px[i] = mix(base.px[i], effect.px[i], m)
    } }
    return out
}

fun rotate90(img: Img): Img {
    val out = Img(img.h, img.w)
    for (y in 0 until img.h) for (x in 0 until img.w) {
        // clockwise: (x, y) -> (h - 1 - y, x)
        out.px[x * out.w + (img.h - 1 - y)] = img.px[y * img.w + x]
    }
    return out
}

fun flipH(img: Img): Img {
    val out = Img(img.w, img.h)
    for (y in 0 until img.h) for (x in 0 until img.w) out.px[y * img.w + (img.w - 1 - x)] = img.px[y * img.w + x]
    return out
}

fun crop(img: Img, l: Int, t: Int, w: Int, h: Int): Img {
    val cl = l.coerceIn(0, img.w - 1)
    val ct = t.coerceIn(0, img.h - 1)
    val cw = w.coerceIn(1, img.w - cl)
    val ch = h.coerceIn(1, img.h - ct)
    val out = Img(cw, ch)
    for (y in 0 until ch) System.arraycopy(img.px, (ct + y) * img.w + cl, out.px, y * cw, cw)
    return out
}

/** Cheap deterministic per-pixel noise in -1..1. */
fun hashNoise(x: Int, y: Int): Float {
    var n = x * 374761393 + y * 668265263
    n = (n xor (n ushr 13)) * 1274126177
    n = n xor (n ushr 16)
    return ((n and 0xFFFF) / 32767.5f) - 1f
}
