package com.chucho.fixplus.ml

import android.graphics.Bitmap
import android.graphics.PointF
import com.chucho.fixplus.core.FaceLm
import com.chucho.fixplus.core.Masks
import com.chucho.fixplus.core.PoseLm
import com.chucho.fixplus.core.Pt
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceContour
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.accurate.AccuratePoseDetectorOptions
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.tasks.await
import kotlin.math.max

/** On-device ML Kit wrappers. Everything runs on the phone; no photo ever leaves it. */
object Vision {

    private val faceDetector by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
                .setMinFaceSize(0.05f)
                .build()
        )
    }

    private val poseDetector by lazy {
        PoseDetection.getClient(
            AccuratePoseDetectorOptions.Builder()
                .setDetectorMode(AccuratePoseDetectorOptions.SINGLE_IMAGE_MODE)
                .build()
        )
    }

    private val segmenter by lazy {
        Segmentation.getClient(
            SelfieSegmenterOptions.Builder()
                .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
                .build()
        )
    }

    private fun scaled(bmp: Bitmap, maxSide: Int): Pair<Bitmap, Float> {
        val m = max(bmp.width, bmp.height)
        if (m <= maxSide) return bmp to 1f
        val k = maxSide.toFloat() / m
        return Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt(), (bmp.height * k).toInt(), true) to k
    }

    /** The most prominent face with full contours, in the bitmap's pixel coordinates. */
    suspend fun face(bmp: Bitmap): FaceLm? = runCatching {
        val (small, k) = scaled(bmp, 1600)
        val faces = faceDetector.process(InputImage.fromBitmap(small, 0)).await()
        val f = faces.filter { it.getContour(FaceContour.FACE) != null }
            .maxByOrNull { it.boundingBox.width() * it.boundingBox.height() } ?: return@runCatching null
        toLm(f, 1f / k)
    }.getOrNull()

    private fun toLm(f: Face, s: Float): FaceLm? {
        fun c(type: Int): List<Pt> = f.getContour(type)?.points?.map { p: PointF -> Pt(p.x * s, p.y * s) } ?: emptyList()
        val face = c(FaceContour.FACE)
        if (face.size < 8) return null
        return FaceLm(
            face = face,
            leftEye = c(FaceContour.LEFT_EYE),
            rightEye = c(FaceContour.RIGHT_EYE),
            leftBrow = c(FaceContour.LEFT_EYEBROW_TOP) + c(FaceContour.LEFT_EYEBROW_BOTTOM),
            rightBrow = c(FaceContour.RIGHT_EYEBROW_TOP) + c(FaceContour.RIGHT_EYEBROW_BOTTOM),
            upperLipTop = c(FaceContour.UPPER_LIP_TOP),
            upperLipBottom = c(FaceContour.UPPER_LIP_BOTTOM),
            lowerLipTop = c(FaceContour.LOWER_LIP_TOP),
            lowerLipBottom = c(FaceContour.LOWER_LIP_BOTTOM),
            noseBridge = c(FaceContour.NOSE_BRIDGE),
            noseBottom = c(FaceContour.NOSE_BOTTOM),
        )
    }

    suspend fun pose(bmp: Bitmap): PoseLm? = runCatching {
        val (small, k) = scaled(bmp, 1280)
        val pose: Pose = poseDetector.process(InputImage.fromBitmap(small, 0)).await()
        val s = 1f / k
        fun p(type: Int): Pt? = pose.getPoseLandmark(type)
            ?.takeIf { it.inFrameLikelihood > 0.5f }
            ?.position?.let { Pt(it.x * s, it.y * s) }
        val lm = PoseLm(
            nose = p(PoseLandmark.NOSE),
            lShoulder = p(PoseLandmark.LEFT_SHOULDER), rShoulder = p(PoseLandmark.RIGHT_SHOULDER),
            lElbow = p(PoseLandmark.LEFT_ELBOW), rElbow = p(PoseLandmark.RIGHT_ELBOW),
            lWrist = p(PoseLandmark.LEFT_WRIST), rWrist = p(PoseLandmark.RIGHT_WRIST),
            lHip = p(PoseLandmark.LEFT_HIP), rHip = p(PoseLandmark.RIGHT_HIP),
            lKnee = p(PoseLandmark.LEFT_KNEE), rKnee = p(PoseLandmark.RIGHT_KNEE),
            lAnkle = p(PoseLandmark.LEFT_ANKLE), rAnkle = p(PoseLandmark.RIGHT_ANKLE),
        )
        if (lm.hasTorso) lm else null
    }.getOrNull()

    /** 0..1 person mask at the bitmap's full size. */
    suspend fun person(bmp: Bitmap): FloatArray? = runCatching {
        val (small, _) = scaled(bmp, 1024)
        val mask = segmenter.process(InputImage.fromBitmap(small, 0)).await()
        val mw = mask.width; val mh = mask.height
        val buf = mask.buffer
        buf.rewind()
        val raw = FloatArray(mw * mh) { buf.float }
        Masks.upscale(raw, mw, mh, bmp.width, bmp.height)
    }.getOrNull()
}
