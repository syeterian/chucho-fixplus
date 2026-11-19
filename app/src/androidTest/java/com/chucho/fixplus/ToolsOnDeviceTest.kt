package com.chucho.fixplus

import android.graphics.Bitmap
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.chucho.fixplus.core.BgMode
import com.chucho.fixplus.core.BodyKnob
import com.chucho.fixplus.core.Effect
import com.chucho.fixplus.core.FaceKnob
import com.chucho.fixplus.core.FaceLm
import com.chucho.fixplus.core.Filters
import com.chucho.fixplus.core.Img
import com.chucho.fixplus.core.PoseLm
import com.chucho.fixplus.core.Pt
import com.chucho.fixplus.core.rgbI
import com.chucho.fixplus.editor.AdjustKnob
import com.chucho.fixplus.editor.AdjustSession
import com.chucho.fixplus.editor.AutoSession
import com.chucho.fixplus.editor.BackgroundSession
import com.chucho.fixplus.editor.BodySession
import com.chucho.fixplus.editor.CropSession
import com.chucho.fixplus.editor.EffectsSession
import com.chucho.fixplus.editor.FaceSession
import com.chucho.fixplus.editor.FilterSession
import com.chucho.fixplus.editor.MakeupPart
import com.chucho.fixplus.editor.MakeupSession
import com.chucho.fixplus.editor.RecolorSession
import com.chucho.fixplus.editor.ReshapeMode
import com.chucho.fixplus.editor.ReshapeSession
import com.chucho.fixplus.editor.RetouchMode
import com.chucho.fixplus.editor.RetouchSession
import com.chucho.fixplus.editor.Session
import com.chucho.fixplus.editor.StretchSession
import com.chucho.fixplus.editor.TextSession
import com.chucho.fixplus.editor.TouchEv
import com.chucho.fixplus.editor.TouchKind
import com.chucho.fixplus.io.ImageIO
import com.chucho.fixplus.ml.Vision
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Runs every tool and mode on a real Android runtime, plus ML Kit and an app launch. */
@RunWith(AndroidJUnit4::class)
class ToolsOnDeviceTest {

    private fun photo(w: Int = 900, h: Int = 1200) = Img(w, h).also { img ->
        for (y in 0 until h) for (x in 0 until w) {
            val dx = (x - 450f) / 180f
            val dy = (y - 400f) / 240f
            img.px[y * w + x] = if (dx * dx + dy * dy < 1f) rgbI(224, 172, 140) else rgbI(40 + x / 10, 90, 160 - y / 12)
        }
    }

    private fun ring(cx: Float, cy: Float, rx: Float, ry: Float, n: Int) = List(n) {
        val a = it * 2 * Math.PI / n
        Pt(cx + rx * kotlin.math.cos(a).toFloat(), cy + ry * kotlin.math.sin(a).toFloat())
    }

    private val face = FaceLm(
        face = ring(450f, 400f, 180f, 240f, 36),
        leftEye = ring(380f, 350f, 36f, 16f, 16),
        rightEye = ring(520f, 350f, 36f, 16f, 16),
        leftBrow = ring(380f, 300f, 44f, 10f, 10),
        rightBrow = ring(520f, 300f, 44f, 10f, 10),
        upperLipTop = ring(450f, 524f, 60f, 20f, 12).filter { it.y <= 524f },
        upperLipBottom = ring(450f, 530f, 48f, 8f, 12).filter { it.y <= 530f },
        lowerLipTop = ring(450f, 530f, 48f, 8f, 12).filter { it.y >= 530f },
        lowerLipBottom = ring(450f, 530f, 60f, 28f, 12).filter { it.y >= 530f },
        noseBridge = listOf(Pt(450f, 360f), Pt(450f, 400f), Pt(450f, 440f)),
        noseBottom = listOf(Pt(420f, 460f), Pt(450f, 470f), Pt(480f, 460f)),
    )

    private val pose = PoseLm(
        nose = Pt(450f, 400f), lShoulder = Pt(300f, 700f), rShoulder = Pt(600f, 700f),
        lElbow = Pt(260f, 900f), rElbow = Pt(640f, 900f), lWrist = Pt(250f, 1050f), rWrist = Pt(650f, 1050f),
        lHip = Pt(350f, 1000f), rHip = Pt(550f, 1000f), lKnee = null, rKnee = null, lAnkle = null, rAnkle = null,
    )

    private fun strokes(s: Session) {
        s.events.add(TouchEv(TouchKind.DOWN, 400f, 500f))
        for (i in 1..12) s.events.add(TouchEv(TouchKind.MOVE, 400f + i * 10, 500f + i * 6))
        s.events.add(TouchEv(TouchKind.UP, 520f, 572f))
    }

    private fun check(s: Session) {
        val out = s.render()
        assertTrue(out.w > 0 && out.h > 0)
        ImageIO.toBitmap(s.finish())
    }

    @Test
    fun everyToolRuns() {
        val base = photo()
        val person = FloatArray(base.w * base.h) { 0.9f }

        check(AutoSession(base, face, person))
        check(AutoSession(base, null, null))

        check(FaceSession(base, face).apply { FaceKnob.entries.forEach { values[it] = 0.7f } })
        check(FaceSession(base, null))
        check(BodySession(base, pose).apply { BodyKnob.entries.forEach { values[it] = 0.6f } })

        for (m in ReshapeMode.entries) check(ReshapeSession(base).apply { mode = m; strokes(this) })
        check(StretchSession(base).apply { amount = 0.3f; strokes(this) })

        for (m in RetouchMode.entries) check(RetouchSession(base, face, person).apply {
            mode = m; tone = 0.4f; requestAutoTeeth(); strokes(this)
        })

        check(MakeupSession(base, face).apply { MakeupPart.entries.forEach { amounts[it] = 0.8f } })
        check(RecolorSession(base).apply { strokes(this) })
        for (m in BgMode.entries) check(BackgroundSession(base, person).apply { mode = m })
        for (e in Effect.entries) check(EffectsSession(base).apply { effect = e; amount = 0.8f; color = 0xFF3F7DFF.toInt() })
        for (i in Filters.all.indices) check(FilterSession(base).apply { index = i })
        check(AdjustSession(base).apply { AdjustKnob.entries.forEach { params = it.set(params, 0.5f) } })
        check(TextSession(base).apply { text = "Hello\nChucho"; strokes(this) })
        check(CropSession(base).apply { aspect = 1f; zoom = 0.6f; rotate(); flip(); strokes(this) })
    }

    @Test
    fun undoInsideToolsRestoresState() {
        val base = photo()
        // brush tool: paint, snapshot, undo back to nothing
        val r = ReshapeSession(base)
        val empty = r.snapshot()
        strokes(r)
        val painted = r.render()
        assertTrue(!painted.px.contentEquals(base.px))
        assertTrue(r.snapshot() != empty)
        r.restore(empty!!)
        assertTrue(r.render().px.contentEquals(base.px))
        // param tool: slider change then restore
        val f = FaceSession(base, face)
        val s0 = f.snapshot()
        f.values[FaceKnob.SLIM] = 0.8f
        assertTrue(f.snapshot() != s0)
        f.restore(s0)
        assertTrue(f.render().px.contentEquals(base.px))
        // retouch heal + auto teeth undo
        val t = RetouchSession(base, face, null).apply { mode = RetouchMode.HEAL; smoothAmount = 0f }
        val t0 = t.snapshot()
        strokes(t); t.requestAutoTeeth(); t.render()
        t.restore(t0)
        assertTrue(t.render().px.contentEquals(base.px))
    }

    @Test
    fun mlKitRunsWithoutCrashing() {
        runBlocking {
            val bmp: Bitmap = ImageIO.toBitmap(photo(640, 800))
            Vision.face(bmp)
            Vision.pose(bmp)
            val mask = Vision.person(bmp)
            assertTrue(mask == null || mask.size == 640 * 800)
        }
    }

    @Test
    fun appLaunches() {
        ActivityScenario.launch(MainActivity::class.java).use { }
    }
}
