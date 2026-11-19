package com.chucho.fixplus.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Every value is -1..1 (0 = no change) unless noted. */
data class AdjustParams(
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val vibrance: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val clarity: Float = 0f,   // 0..1
    val sharpen: Float = 0f,   // 0..1
    val fade: Float = 0f,      // 0..1
    val vignette: Float = 0f,  // 0..1
    val grain: Float = 0f,     // 0..1
    val shadowTint: Int = 0,   // split toning colours (0 = off)
    val highlightTint: Int = 0,
    val split: Float = 0f,     // 0..1
) {
    fun scaled(k: Float) = AdjustParams(
        brightness * k, contrast * k, saturation * k, vibrance * k, warmth * k, tint * k, highlights * k, shadows * k,
        clarity * k, sharpen * k, fade * k, vignette * k, grain * k, shadowTint, highlightTint, split * k,
    )

    val isIdentity get() = this == AdjustParams() || this.copy(shadowTint = 0, highlightTint = 0) == AdjustParams()
}

object Adjust {

    fun apply(img: Img, p: AdjustParams): Img {
        if (p.isIdentity) return img
        val w = img.w; val h = img.h
        val n = w * h
        var src = img
        if (p.sharpen > 0f || p.clarity > 0f) {
            val sharp = img.copy()
            val c = FloatArray(n); val acc = FloatArray(n); val b = FloatArray(n); val tmp = FloatArray(n)
            val cr = max(4, min(w, h) / 60)
            for (ch in 0..2) {
                channel(img, ch, c)
                System.arraycopy(c, 0, acc, 0, n)
                if (p.sharpen > 0f) {
                    boxBlurInto(c, b, tmp, w, h, 1)
                    for (i in 0 until n) acc[i] += (c[i] - b[i]) * p.sharpen * 1.6f
                }
                if (p.clarity > 0f) {
                    System.arraycopy(c, 0, b, 0, n)
                    softBlurInPlace(b, tmp, w, h, cr)
                    for (i in 0 until n) {
                        val mid = 1f - kotlin.math.abs(c[i] - 0.5f) * 2f
                        acc[i] += (c[i] - b[i]) * p.clarity * 0.9f * (0.4f + 0.6f * mid)
                    }
                }
                writeChannel(sharp, ch, acc)
            }
            src = sharp
        }
        val sp = src.px

        val sR = red(p.shadowTint) / 255f - 0.5f; val sG = green(p.shadowTint) / 255f - 0.5f; val sB = blue(p.shadowTint) / 255f - 0.5f
        val hR = red(p.highlightTint) / 255f - 0.5f; val hG = green(p.highlightTint) / 255f - 0.5f; val hB = blue(p.highlightTint) / 255f - 0.5f
        val useSplit = p.split > 0f && (p.shadowTint != 0 || p.highlightTint != 0)
        val cx = w / 2f; val cy = h / 2f
        val diag = sqrt(cx * cx + cy * cy)
        val out = Img(w, h)
        Par.rows(h) { ya, yb -> for (y in ya until yb) for (x in 0 until w) {
            val i = y * w + x
            val px0 = sp[i]
            var r = red(px0) / 255f; var g = green(px0) / 255f; var b = blue(px0) / 255f

            if (p.brightness != 0f) {
                val k = p.brightness * 0.35f
                if (k > 0) { r += (1 - r) * k; g += (1 - g) * k; b += (1 - b) * k } else { r *= 1 + k; g *= 1 + k; b *= 1 + k }
            }
            if (p.contrast != 0f) {
                val k = 1f + p.contrast * 0.55f
                r = (r - 0.5f) * k + 0.5f; g = (g - 0.5f) * k + 0.5f; b = (b - 0.5f) * k + 0.5f
            }
            if (p.highlights != 0f || p.shadows != 0f) {
                val l = (0.299f * r + 0.587f * g + 0.114f * b).coerceIn(0f, 1f)
                val d = p.shadows * 0.3f * (1 - l) * (1 - l) + p.highlights * 0.3f * l * l
                r += d; g += d; b += d
            }
            if (p.warmth != 0f) { r += p.warmth * 0.07f; b -= p.warmth * 0.07f }
            if (p.tint != 0f) { g -= p.tint * 0.06f; r += p.tint * 0.02f; b += p.tint * 0.02f }
            if (p.saturation != 0f || p.vibrance != 0f) {
                val l = 0.299f * r + 0.587f * g + 0.114f * b
                val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
                val sat = mx - mn
                val k = 1f + p.saturation + p.vibrance * (1f - sat) * 1.2f
                r = l + (r - l) * k; g = l + (g - l) * k; b = l + (b - l) * k
            }
            if (useSplit) {
                val l = (0.299f * r + 0.587f * g + 0.114f * b).coerceIn(0f, 1f)
                val ws = (1 - l) * p.split * 0.35f; val wh = l * p.split * 0.35f
                if (p.shadowTint != 0) { r += sR * ws; g += sG * ws; b += sB * ws }
                if (p.highlightTint != 0) { r += hR * wh; g += hG * wh; b += hB * wh }
            }
            if (p.fade > 0f) {
                val k = p.fade
                r = r * (1 - k * 0.22f) + k * 0.1f; g = g * (1 - k * 0.22f) + k * 0.1f; b = b * (1 - k * 0.22f) + k * 0.11f
            }
            if (p.vignette > 0f) {
                val d = dist(x.toFloat(), y.toFloat(), cx, cy) / diag
                val k = 1f - p.vignette * 0.75f * smoothstep(0.35f, 1.05f, d)
                r *= k; g *= k; b *= k
            }
            if (p.grain > 0f) {
                val nz = hashNoise(x, y) * p.grain * 0.09f
                r += nz; g += nz; b += nz
            }
            out.px[i] = rgb(r * 255f, g * 255f, b * 255f)
        } }
        return out
    }
}

data class Filter(val name: String, val params: AdjustParams)

object Filters {
    private fun c(hex: Long) = (hex and 0xFFFFFFFF).toInt()

    val all = listOf(
        Filter("Original", AdjustParams()),
        Filter("Glow", AdjustParams(brightness = 0.12f, contrast = -0.05f, saturation = 0.1f, warmth = 0.25f, highlights = -0.2f, shadows = 0.25f)),
        Filter("Peach", AdjustParams(brightness = 0.1f, saturation = -0.05f, warmth = 0.35f, tint = 0.15f, fade = 0.25f, highlightTint = c(0xFFFFC2A8), split = 0.6f)),
        Filter("Rosé", AdjustParams(brightness = 0.06f, saturation = -0.1f, tint = 0.35f, fade = 0.2f, highlightTint = c(0xFFFFB3C7), split = 0.7f)),
        Filter("Golden", AdjustParams(contrast = 0.1f, saturation = 0.12f, warmth = 0.6f, highlights = -0.1f, highlightTint = c(0xFFFFD27A), split = 0.6f)),
        Filter("Vivid", AdjustParams(contrast = 0.22f, saturation = 0.3f, vibrance = 0.3f, clarity = 0.25f)),
        Filter("Clean", AdjustParams(brightness = 0.12f, contrast = 0.05f, saturation = -0.08f, warmth = -0.08f, highlights = -0.15f, shadows = 0.2f)),
        Filter("Film", AdjustParams(contrast = 0.12f, saturation = -0.12f, warmth = 0.15f, fade = 0.4f, grain = 0.45f, shadowTint = c(0xFF3D6B73), highlightTint = c(0xFFFFD9A8), split = 0.5f)),
        Filter("Cinema", AdjustParams(contrast = 0.2f, saturation = -0.05f, shadowTint = c(0xFF1F6F80), highlightTint = c(0xFFFF9A4D), split = 0.9f, vignette = 0.3f)),
        Filter("Cool", AdjustParams(brightness = 0.04f, contrast = 0.08f, warmth = -0.45f, tint = -0.05f)),
        Filter("Pastel", AdjustParams(brightness = 0.15f, contrast = -0.2f, saturation = -0.15f, fade = 0.35f, highlightTint = c(0xFFE7D2FF), split = 0.5f)),
        Filter("Moody", AdjustParams(brightness = -0.1f, contrast = 0.25f, saturation = -0.25f, highlights = -0.25f, vignette = 0.5f, shadowTint = c(0xFF2B3A55), split = 0.6f)),
        Filter("Mono", AdjustParams(saturation = -1f, contrast = 0.1f)),
        Filter("Noir", AdjustParams(saturation = -1f, contrast = 0.45f, clarity = 0.3f, vignette = 0.45f, grain = 0.3f)),
        Filter("Vintage", AdjustParams(contrast = -0.05f, saturation = -0.3f, warmth = 0.3f, fade = 0.5f, vignette = 0.4f, grain = 0.5f, highlightTint = c(0xFFFFE0A3), split = 0.5f)),
    )
}
