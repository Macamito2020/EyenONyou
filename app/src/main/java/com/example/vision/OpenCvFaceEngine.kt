package com.example.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.example.data.model.ResidentWithFaces
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import org.opencv.objdetect.FaceDetectorYN
import org.opencv.objdetect.FaceRecognizerSF
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.sqrt

data class ResidentFaceMatch(
    val residentId: Long,
    val residentName: String,
    val similarity: Float
)

data class FaceFrameAnalysisResult(
    val detectedFacesCount: Int,
    val matchedResidents: List<ResidentFaceMatch>,
    val unknownCount: Int,
    val bestUnknownSimilarity: Float
)

/**
 * On-device face detection (YuNet / FaceDetectorYN) and recognition (SFace / FaceRecognizerSF)
 * powered exclusively by OpenCV for Android. Never calls cloud AI/Gemini.
 */
object OpenCvFaceEngine {
    const val EMBEDDING_SIZE = 128
    const val COSINE_MATCH_THRESHOLD = 0.363f

    private const val SCORE_THRESHOLD = 0.65f
    private const val NMS_THRESHOLD = 0.3f
    private const val TOP_K = 5000

    private val lock = Any()

    @Volatile
    private var isOpenCvLoaded = false
    private var detector: FaceDetectorYN? = null
    private var recognizer: FaceRecognizerSF? = null
    private var loadedYunetPath: String? = null
    private var loadedSfacePath: String? = null

    fun ensureInitialized(context: Context): Boolean {
        if (!OpenCvModelManager.areModelsReady(context)) return false
        val yunetPath = OpenCvModelManager.yunetFile(context).absolutePath
        val sfacePath = OpenCvModelManager.sfaceFile(context).absolutePath

        synchronized(lock) {
            if (!isOpenCvLoaded) {
                isOpenCvLoaded = OpenCVLoader.initLocal()
                if (!isOpenCvLoaded) return false
            }

            if (detector == null || loadedYunetPath != yunetPath) {
                detector = FaceDetectorYN.create(
                    yunetPath,
                    "",
                    Size(320.0, 320.0),
                    SCORE_THRESHOLD,
                    NMS_THRESHOLD,
                    TOP_K
                )
                loadedYunetPath = yunetPath
            }

            if (recognizer == null || loadedSfacePath != sfacePath) {
                recognizer = FaceRecognizerSF.create(sfacePath, "")
                loadedSfacePath = sfacePath
            }

            return detector != null && recognizer != null
        }
    }

    /**
     * Detects the largest face in [bitmap], aligns it with YuNet landmarks, and computes
     * the 128-value SFace embedding. Returns null if no face is found.
     */
    fun extractPrimaryFaceEmbedding(context: Context, bitmap: Bitmap): FloatArray? {
        if (!ensureInitialized(context)) return null
        val prepared = scaleDown(ensureArgb8888(bitmap), maxDimension = 960)
        val shouldRecyclePrepared = prepared !== bitmap

        return synchronized(lock) {
            val det = detector ?: return@synchronized null
            val rec = recognizer ?: return@synchronized null

            val rgba = Mat()
            val bgr = Mat()
            val faces = Mat()
            try {
                Utils.bitmapToMat(prepared, rgba)
                Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
                det.setInputSize(Size(bgr.cols().toDouble(), bgr.rows().toDouble()))
                det.detect(bgr, faces)

                if (faces.rows() <= 0) return@synchronized null

                var bestRow = 0
                var bestArea = 0f
                for (r in 0 until faces.rows()) {
                    val w = faces.get(r, 2)?.firstOrNull()?.toFloat() ?: 0f
                    val h = faces.get(r, 3)?.firstOrNull()?.toFloat() ?: 0f
                    val area = w * h
                    if (area > bestArea) {
                        bestArea = area
                        bestRow = r
                    }
                }

                extractEmbeddingForRow(rec, bgr, faces, bestRow)
            } finally {
                faces.release()
                bgr.release()
                rgba.release()
                if (shouldRecyclePrepared && !prepared.isRecycled) prepared.recycle()
            }
        }
    }

    /**
     * Analyzes a CameraX frame bitmap (~2 fps) against all stored resident embeddings
     * using cosine similarity with threshold 0.363.
     */
    fun analyzeFrame(
        context: Context,
        bitmap: Bitmap,
        rotationDegrees: Int,
        residents: List<ResidentWithFaces>
    ): FaceFrameAnalysisResult? {
        if (!ensureInitialized(context)) return null
        val rotated = if (rotationDegrees != 0) rotateBitmap(bitmap, rotationDegrees) else bitmap
        val prepared = scaleDown(ensureArgb8888(rotated), maxDimension = 640)

        return synchronized(lock) {
            val det = detector ?: return@synchronized null
            val rec = recognizer ?: return@synchronized null

            val rgba = Mat()
            val bgr = Mat()
            val faces = Mat()
            try {
                Utils.bitmapToMat(prepared, rgba)
                Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
                det.setInputSize(Size(bgr.cols().toDouble(), bgr.rows().toDouble()))
                det.detect(bgr, faces)

                val count = faces.rows()
                if (count <= 0) {
                    return@synchronized FaceFrameAnalysisResult(
                        detectedFacesCount = 0,
                        matchedResidents = emptyList(),
                        unknownCount = 0,
                        bestUnknownSimilarity = 0f
                    )
                }

                val matched = mutableListOf<ResidentFaceMatch>()
                var unknownCount = 0
                var highestUnknownSim = 0f

                for (r in 0 until count) {
                    val embedding = extractEmbeddingForRow(rec, bgr, faces, r) ?: continue
                    val match = findBestMatch(embedding, residents)
                    if (match != null) {
                        matched += match
                    } else {
                        unknownCount++
                        val bestSim = maxSimilarity(embedding, residents)
                        if (bestSim > highestUnknownSim) highestUnknownSim = bestSim
                    }
                }

                FaceFrameAnalysisResult(
                    detectedFacesCount = count,
                    matchedResidents = matched,
                    unknownCount = unknownCount,
                    bestUnknownSimilarity = highestUnknownSim
                )
            } finally {
                faces.release()
                bgr.release()
                rgba.release()
                if (prepared !== rotated && !prepared.isRecycled) prepared.recycle()
                if (rotated !== bitmap && !rotated.isRecycled) rotated.recycle()
            }
        }
    }

    private fun extractEmbeddingForRow(
        recognizer: FaceRecognizerSF,
        bgr: Mat,
        faces: Mat,
        rowIndex: Int
    ): FloatArray? {
        val faceRow = faces.row(rowIndex)
        val aligned = Mat()
        val feature = Mat()
        return try {
            recognizer.alignCrop(bgr, faceRow, aligned)
            recognizer.feature(aligned, feature)
            val total = feature.rows() * feature.cols()
            if (total != EMBEDDING_SIZE) return null

            val raw = FloatArray(total)
            feature.get(0, 0, raw)
            l2Normalize(raw)
        } finally {
            feature.release()
            aligned.release()
            faceRow.release()
        }
    }

    fun findBestMatch(
        probe: FloatArray,
        residents: List<ResidentWithFaces>,
        threshold: Float = COSINE_MATCH_THRESHOLD
    ): ResidentFaceMatch? {
        var bestResidentId = -1L
        var bestName = ""
        var bestSim = -1f

        for (entry in residents) {
            for (face in entry.faces) {
                val stored = face.embeddingArray()
                if (stored.size != EMBEDDING_SIZE) continue
                val sim = cosineSimilarity(probe, stored)
                if (sim > bestSim) {
                    bestSim = sim
                    bestResidentId = entry.resident.id
                    bestName = entry.resident.name
                }
            }
        }

        return if (bestResidentId >= 0L && bestSim >= threshold) {
            ResidentFaceMatch(
                residentId = bestResidentId,
                residentName = bestName,
                similarity = bestSim
            )
        } else {
            null
        }
    }

    private fun maxSimilarity(probe: FloatArray, residents: List<ResidentWithFaces>): Float {
        var best = 0f
        for (entry in residents) {
            for (face in entry.faces) {
                val stored = face.embeddingArray()
                if (stored.size != EMBEDDING_SIZE) continue
                val sim = cosineSimilarity(probe, stored)
                if (sim > best) best = sim
            }
        }
        return best
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size || a.isEmpty()) return 0f
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            val av = a[i].toDouble()
            val bv = b[i].toDouble()
            dot += av * bv
            normA += av * av
            normB += bv * bv
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom > 1e-12) (dot / denom).toFloat() else 0f
    }

    private fun l2Normalize(vec: FloatArray): FloatArray {
        var sumSq = 0.0
        for (v in vec) sumSq += v.toDouble() * v.toDouble()
        val norm = sqrt(sumSq)
        if (norm <= 1e-12) return vec
        return FloatArray(vec.size) { (vec[it] / norm).toFloat() }
    }

    fun decodeBitmapFromUri(context: Context, uri: Uri, maxDimension: Int = 1024): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (max(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > maxDimension * 2) {
                sampleSize *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null

            val rotationDegrees = context.contentResolver.openInputStream(uri)?.use { stream ->
                when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0

            val oriented = if (rotationDegrees != 0) rotateBitmap(decoded, rotationDegrees) else decoded
            val scaled = scaleDown(ensureArgb8888(oriented), maxDimension)
            if (oriented !== decoded && !oriented.isRecycled && scaled !== oriented) oriented.recycle()
            if (decoded !== scaled && !decoded.isRecycled) decoded.recycle()
            scaled
        } catch (_: Exception) {
            null
        }
    }

    fun compressJpeg(bitmap: Bitmap, quality: Int = 85): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }

    private fun ensureArgb8888(bitmap: Bitmap): Bitmap {
        return if (bitmap.config == Bitmap.Config.ARGB_8888) bitmap
        else bitmap.copy(Bitmap.Config.ARGB_8888, false)
    }

    private fun scaleDown(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val maxSide = max(bitmap.width, bitmap.height)
        if (maxSide <= maxDimension) return bitmap
        val scale = maxDimension.toFloat() / maxSide.toFloat()
        val newW = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val newH = (bitmap.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    private fun rotateBitmap(bitmap: Bitmap, degrees: Int): Bitmap {
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
