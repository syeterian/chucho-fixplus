package com.chucho.fixplus.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class Effect(val label: String) {
    GLOW("Glow"), DREAMY("Dreamy"), LEAK("Light leak"), SUNSET("Sunset"), DUOTONE("Duotone"), RGB("RGB split"), BLOOM("Sparkle"),
}

object Effects {

    fun apply(img: Img, e: Effect, amount: Float, color: Int): Img {
        if (amount <= 0f) return img
        return when (e) {
            Effect.GLOW -> glow(img, amount, 0.55f, false)
            Effect.DREAMY -> glow(img, amount, 0.9f, true)
            Effect.BLOOM -> bloom(img, amount)
            Effect.LEAK -> leak(img, amount, color)
            Effect.SUNSET -> gradientOverlay(img, amount, 0xFFFF7A59.toInt(), 0xFF7B5CFF.toInt())
            Effect.DUOTONE -> duotone(img, amount, color)
            Effect.RGB -> rgbSplit(img, amount)
        }
    }

    /** Screen-blend a blurred copy of the brighter parts. */
    private fun glow(img: Img, amount: Float, threshold: Float, soft: Boolean): Img {
        val w = img.w; val h = img.h
        val n = w * h
        val r = max(4, min(w, h) / (if (soft) 25 else 40))
        val weight = FloatArray(n)
        Par.rows(n) { a, z -> for (i in a until z) weight[i] = smoothstep(threshold - 0.35f, threshold + 0.25f, lum(img.px[i]) / 255f) }
        val out = img.copy()
        val buf = FloatArray(n)
        val tmp = FloatArray(n)
        val k = amount * (if (soft) 1.1f else 0.9f)
        val t = min(1f, amount * 1.5f)
        for (ch in 0..2) {
            channel(img, ch, buf)
            Par.rows(n) { a, z -> for (i in a until z) buf[i] *= weight[i] }
            softBlurInPlace(buf, tmp, w, h, r)
            val shift = 16 - ch * 8
            Par.rows(n) { a, z ->
                for (i in a until z) {
                    val v0 = ((img.px[i] shr shift) and 255) / 255f
                    var v = if (soft) v0 * 0.85f + buf[i] * 0.15f else v0
                    v = 1 - (1 - v) * (1 - buf[i] * k)
                    buf[i] = v0 + (v - v0) * t
                }
            }
            writeChannel(out, ch, buf)
        }
        return out
    }

    /** Tiny star sparkles on the brightest highlights. */
    private fun bloom(img: Img, amount: Float): Img {
        val out = glow(img, amount * 0.6f, 0.75f, false)
        val w = img.w; val h = img.h
        val step = max(6, min(w, h) / 45)
        val arm = max(4, min(w, h) / 70)
        var y = step / 2
        while (y < h) {
            var x = step / 2
            while (x < w) {
                // brightest pixel in the cell
                var best = -1f; var bx = x; var by = y
                for (yy in max(0, y - step / 2) until min(h, y + step / 2)) for (xx in max(0, x - step / 2) until min(w, x + step / 2)) {
                    val l = lum(img.px[yy * w + xx])
                    if (l > best) { best = l; bx = xx; by = yy }
                }
                if (best > 235f && hashNoise(bx, by) > 0.55f - amount * 0.5f) star(out, bx, by, (arm * (0.6f + amount)).roundToInt())
                x += step
            }
            y += step
        }
        return out
    }

    private fun star(img: Img, cx: Int, cy: Int, arm: Int) {
        for (k in -arm..arm) {
            val a = 1f - kotlin.math.abs(k) / (arm + 1f)
            val v = a * a
            plot(img, cx + k, cy, v); plot(img, cx, cy + k, v)
            if (kotlin.math.abs(k) < arm / 2) { plot(img, cx + k, cy + k, v * 0.5f); plot(img, cx + k, cy - k, v * 0.5f) }
        }
    }

    private fun plot(img: Img, x: Int, y: Int, a: Float) {
        if (x < 0 || y < 0 || x >= img.w || y >= img.h) return
        val i = y * img.w + x
        img.px[i] = mix(img.px[i], 0xFFFFFFFF.toInt(), a)
    }

    /** Warm light leak from a corner, screen blend. */
    private fun leak(img: Img, amount: Float, color: Int): Img {
        val w = img.w; val h = img.h
        val out = Img(w, h)
        val col = if (color == 0) 0xFFFF8A3D.toInt() else color
        val cr = red(col) / 255f; val cg = green(col) / 255f; val cb = blue(col) / 255f
        val diag = kotlin.math.sqrt((w * w + h * h).toFloat())
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            val d = dist(x.toFloat(), y.toFloat(), w * 1.0f, h * 0.05f) / diag
            val k = (1f - smoothstep(0.05f, 0.75f, d)) * amount
            val c = img.px[i]
            val r = 1 - (1 - red(c) / 255f) * (1 - cr * k)
            val g = 1 - (1 - green(c) / 255f) * (1 - cg * k)
            val b = 1 - (1 - blue(c) / 255f) * (1 - cb * k)
            out.px[i] = rgb(r * 255, g * 255, b * 255)
        }
        return out
    }

    private fun gradientOverlay(img: Img, amount: Float, top: Int, bottom: Int): Img {
        val out = Img(img.w, img.h)
        for (y in 0 until img.h) {
            val g = mix(top, bottom, y / max(1f, img.h - 1f))
            for (x in 0 until img.w) {
                val i = y * img.w + x
                val c = img.px[i]
                // soft light
                val r = softLight(red(c) / 255f, red(g) / 255f)
                val gg = softLight(green(c) / 255f, green(g) / 255f)
                val b = softLight(blue(c) / 255f, blue(g) / 255f)
                out.px[i] = mix(c, rgb(r * 255, gg * 255, b * 255), amount)
            }
        }
        return out
    }

    private fun softLight(a: Float, b: Float): Float =
        if (b < 0.5f) a - (1 - 2 * b) * a * (1 - a) else a + (2 * b - 1) * ((if (a < 0.25f) ((16 * a - 12) * a + 4) * a else kotlin.math.sqrt(a)) - a)

    private fun duotone(img: Img, amount: Float, color: Int): Img {
        val dark = 0xFF1B1446.toInt()
        val light = if (color == 0) 0xFFFF7AA8.toInt() else color
        val out = Img(img.w, img.h)
        for (i in img.px.indices) {
            val l = lum(img.px[i]) / 255f
            out.px[i] = mix(img.px[i], mix(dark, light, l), amount)
        }
        return out
    }

    private fun rgbSplit(img: Img, amount: Float): Img {
        val s = max(1f, min(img.w, img.h) * 0.012f * amount)
        val out = Img(img.w, img.h)
        for (y in 0 until img.h) for (x in 0 until img.w) {
            val r = red(sample(img, x - s, y.toFloat()))
            val g = green(img.px[y * img.w + x])
            val b = blue(sample(img, x + s, y.toFloat()))
            out.px[y * img.w + x] = rgbI(r, g, b)
        }
        return out
    }
}

enum class BgMode(val label: String) { BLUR("Blur"), POP("Color pop"), COLOR("Color"), GRADIENT("Gradient"), DIM("Dim"), WHITE("Studio") }

object Background {
    /** person: 0..1 mask of the subject. */
    fun apply(img: Img, person: FloatArray, mode: BgMode, amount: Float, color: Int, blurred: () -> Img): Img {
        if (amount <= 0f) return img
        val out = Img(img.w, img.h)
        val w = img.w; val h = img.h
        val bgSource: Img? = if (mode == BgMode.BLUR) blurred() else null
        Par.rows(h) { ya, yb -> for (y in ya until yb) for (x in 0 until w) {
            val i = y * w + x
            val c = img.px[i]
            val bg = when (mode) {
                BgMode.BLUR -> bgSource!!.px[i]
                BgMode.POP -> lum(c).let { rgb(it, it, it) }
                BgMode.COLOR -> color
                BgMode.GRADIENT -> mix(color, 0xFF141218.toInt(), y / max(1f, h - 1f))
                BgMode.DIM -> rgb(red(c) * 0.35f, green(c) * 0.35f, blue(c) * 0.35f)
                BgMode.WHITE -> mix(0xFFFFFFFF.toInt(), 0xFFE9E6EE.toInt(), dist(x.toFloat(), y.toFloat(), w / 2f, h / 2f) / max(w, h))
            }
            val keep = person[i]
            val withBg = mix(bg, c, keep)
            out.px[i] = mix(c, withBg, amount)
        } }
        return out
    }
}
