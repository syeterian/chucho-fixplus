package com.chucho.fixplus.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineTest {
    private fun gradient(w: Int = 120, h: Int = 160) = Img(w, h).also { img ->
        for (y in 0 until h) for (x in 0 until w) img.px[y * w + x] = rgbI(x * 2, y, 128)
    }

    @Test fun identityWarpKeepsPixels() {
        val img = gradient()
        val out = WarpField(img.w, img.h).render(img)
        assertTrue(img.px.contentEquals(out.px))
    }

    @Test fun translateMovesContent() {
        val img = gradient()
        val f = WarpField(img.w, img.h)
        f.translate(60f, 80f, 30f, 10f, 0f)
        val out = f.render(img)
        // the centre now shows what was 10 px to the left
        assertEquals(red(img.px[80 * img.w + 50]), red(out.px[80 * img.w + 60]))
        // far away nothing changes
        assertEquals(img.px[5 * img.w + 5], out.px[5 * img.w + 5])
    }

    @Test fun composedWarpsStayInBounds() {
        val img = gradient()
        val f = WarpField(img.w, img.h)
        repeat(50) { f.push(Pt(it.toFloat(), 80f), Pt(it + 3f, 82f), 25f, 0.8f) }
        f.scaleAt(0f, 0f, 60f, 0.5f)
        f.squeezeX(60f, 80f, 70f, 90f, 0.4f)
        f.squeezeSegment(Pt(10f, 10f), Pt(100f, 150f), 20f, 0.3f)
        f.restore(60f, 80f, 40f, 0.5f)
        f.render(img)
    }

    @Test fun stretchChangesHeight() {
        val img = gradient()
        val out = stretchBand(img, 80, 150, 1.2f)
        assertEquals(img.h + 14, out.h)
        assertEquals(img.px[10 * img.w + 3], out.px[10 * img.w + 3])
        val shorter = stretchBand(img, 80, 150, 0.8f)
        assertEquals(img.h - 14, shorter.h)
    }

    @Test fun adjustIdentityAndFiltersRun() {
        val img = gradient()
        assertTrue(Adjust.apply(img, AdjustParams()).px.contentEquals(img.px))
        for (f in Filters.all) Adjust.apply(img, f.params)
        val bright = Adjust.apply(img, AdjustParams(brightness = 1f))
        assertTrue(lum(bright.px[0]) > lum(img.px[0]))
    }

    @Test fun effectsAndBackgroundsRun() {
        val img = gradient()
        for (e in Effect.entries) Effects.apply(img, e, 0.7f, 0)
        val person = FloatArray(img.w * img.h) { if (it % img.w > 60) 1f else 0f }
        for (m in BgMode.entries) Background.apply(img, person, m, 0.8f, 0xFF00FF00.toInt()) { blurImg(img, 5) }
    }

    @Test fun polygonMaskFillsInside() {
        val w = 100
        val h = 100
        val m = FloatArray(w * h)
        Masks.fillPolygon(m, w, h, Masks.outline(listOf(Pt(20f, 20f), Pt(80f, 20f), Pt(80f, 80f), Pt(20f, 80f))), 0)
        assertEquals(1f, m[50 * w + 50], 0.001f)
        assertEquals(0f, m[5 * w + 5], 0.001f)
    }

    @Test fun retouchRuns() {
        val img = gradient()
        val s = Retouch.smoothSurface(img)
        assertEquals(img.w, s.w)
        val skin = Retouch.skinMask(img, null, null)
        Retouch.skinTone(img, skin, 0.5f)
        Retouch.teethEffect(img)
        val healed = img.copy()
        Retouch.heal(healed, 60f, 80f, 8f)
        Retouch.recolor(img, skin, 0xFF8E3B2E.toInt(), 0.7f)
    }

    @Test fun fastSmoothingMatchesReference() {
        val w = 1200; val h = 1240
        val img = Img(w, h).also { im ->
            for (y in 0 until h) for (x in 0 until w) {
                val n = (hashNoise(x, y) * 18).toInt()
                im.px[y * w + x] = rgbI(200 + n - y / 40, 150 + n, 120 + n + x / 60)
            }
        }
        val fast = Retouch.smoothSurface(img)
        val ref = Retouch.smoothSurfaceReference(img)
        var diff = 0L
        for (i in img.px.indices) diff += kotlin.math.abs(red(fast.px[i]) - red(ref.px[i])) + kotlin.math.abs(green(fast.px[i]) - green(ref.px[i]))
        val mean = diff.toDouble() / (img.px.size * 2)
        assertTrue("mean diff $mean", mean < 4.0)
        // and it really smooths: less noise than the input
        var inVar = 0.0; var outVar = 0.0
        for (y in 1 until h) for (x in 0 until w) {
            inVar += kotlin.math.abs(green(img.px[y * w + x]) - green(img.px[(y - 1) * w + x]))
            outVar += kotlin.math.abs(green(fast.px[y * w + x]) - green(fast.px[(y - 1) * w + x]))
        }
        assertTrue(outVar < inVar * 0.8)
    }

    @Test fun channelRoundTrip() {
        val img = gradient()
        val buf = FloatArray(img.w * img.h)
        val out = img.copy()
        for (ch in 0..2) { channel(img, ch, buf); writeChannel(out, ch, buf) }
        assertTrue(img.px.contentEquals(out.px))
        val b = blurImg(img, 4)
        assertEquals(img.w, b.w)
    }

    @Test fun faceAndBodyShapesWarp() {
        val img = gradient(400, 600)
        val face = syntheticFace()
        val f = WarpField(img.w, img.h)
        FaceShape.build(f, face, FaceKnob.entries.associateWith { 0.8f })
        val out = f.render(img)
        assertNotEquals(img.px.toList(), out.px.toList())
        assertTrue(face.featureMask(img.w, img.h).any { it > 0.5f })

        val pose = PoseLm(
            nose = Pt(200f, 80f), lShoulder = Pt(140f, 150f), rShoulder = Pt(260f, 150f),
            lElbow = Pt(120f, 250f), rElbow = Pt(280f, 250f), lWrist = Pt(115f, 330f), rWrist = Pt(285f, 330f),
            lHip = Pt(160f, 320f), rHip = Pt(240f, 320f), lKnee = Pt(165f, 450f), rKnee = Pt(235f, 450f),
            lAnkle = Pt(170f, 570f), rAnkle = Pt(230f, 570f),
        )
        val g = WarpField(img.w, img.h)
        val band = BodyShape.build(g, pose, BodyKnob.entries.associateWith { 0.7f })
        assertTrue(band != null)
        g.render(img)
    }

    companion object {
        fun ring(cx: Float, cy: Float, rx: Float, ry: Float, n: Int) = List(n) {
            val a = it * 2 * Math.PI / n
            Pt(cx + rx * kotlin.math.cos(a).toFloat(), cy + ry * kotlin.math.sin(a).toFloat())
        }

        fun syntheticFace() = FaceLm(
            face = ring(200f, 200f, 90f, 120f, 36),
            leftEye = ring(165f, 175f, 18f, 8f, 16),
            rightEye = ring(235f, 175f, 18f, 8f, 16),
            leftBrow = ring(165f, 150f, 22f, 5f, 10),
            rightBrow = ring(235f, 150f, 22f, 5f, 10),
            upperLipTop = ring(200f, 262f, 30f, 10f, 12).filter { it.y <= 262f },
            upperLipBottom = ring(200f, 265f, 24f, 4f, 12).filter { it.y <= 265f },
            lowerLipTop = ring(200f, 265f, 24f, 4f, 12).filter { it.y >= 265f },
            lowerLipBottom = ring(200f, 265f, 30f, 14f, 12).filter { it.y >= 265f },
            noseBridge = listOf(Pt(200f, 180f), Pt(200f, 200f), Pt(200f, 220f)),
            noseBottom = listOf(Pt(185f, 230f), Pt(200f, 235f), Pt(215f, 230f)),
        )
    }
}
