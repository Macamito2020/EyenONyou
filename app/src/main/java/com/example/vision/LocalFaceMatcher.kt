package com.example.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import com.example.data.model.Person
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

data class SavedFaceResult(
    val filePath: String,
    val descriptor: String
)

data class FaceMatchResult(
    val person: Person,
    val similarity: Float,
    val confidencePercent: Float
)

/**
 * Local on-device image storage and compact descriptor matcher.
 * All processing and saved face photos stay strictly inside app-private storage (no cloud calls).
 */
object LocalFaceMatcher {

    private const val FACES_DIR = "faces"
    private const val GRID_SIZE = 10
    private const val MATCH_THRESHOLD = 0.88f

    suspend fun saveFaceFromUri(context: Context, uri: Uri): SavedFaceResult? = withContext(Dispatchers.IO) {
        try {
            val bitmap = decodeScaledBitmap(context, uri, 320) ?: return@withContext null
            saveFaceBitmap(context, bitmap)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveFaceBitmap(context: Context, bitmap: Bitmap): SavedFaceResult? = withContext(Dispatchers.IO) {
        try {
            val dir = getFacesDirectory(context)
            val file = File(dir, "face_${UUID.randomUUID()}.jpg")
            verifyInsideDirectory(dir, file)

            val scaled = scaleCenterCrop(bitmap, 320)
            FileOutputStream(file).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            val descriptor = encodeDescriptor(computeDescriptor(scaled))
            SavedFaceResult(filePath = file.canonicalPath, descriptor = descriptor)
        } catch (_: Exception) {
            null
        }
    }

    fun deleteFaceFileIfOwned(context: Context, path: String) {
        if (path.isBlank()) return
        try {
            val dir = getFacesDirectory(context)
            val target = File(path)
            if (target.canonicalPath.startsWith(dir.canonicalPath + File.separator) && target.exists()) {
                target.delete()
            }
        } catch (_: Exception) {
        }
    }

    fun matchFrameAgainstPersons(
        frameBitmap: Bitmap,
        candidates: List<Person>,
        threshold: Float = MATCH_THRESHOLD
    ): FaceMatchResult? {
        if (candidates.isEmpty()) return null
        val liveDescriptor = computeDescriptor(frameBitmap)
        if (liveDescriptor.isEmpty()) return null

        var bestPerson: Person? = null
        var bestSim = -1f

        for (person in candidates) {
            val stored = decodeDescriptor(person.faceDescriptor) ?: continue
            if (stored.size != liveDescriptor.size) continue
            val sim = cosineSimilarity(liveDescriptor, stored)
            if (sim > bestSim) {
                bestSim = sim
                bestPerson = person
            }
        }

        return if (bestPerson != null && bestSim >= threshold) {
            val confidence = ((bestSim.coerceIn(0f, 1f)) * 100f)
            FaceMatchResult(person = bestPerson, similarity = bestSim, confidencePercent = confidence)
        } else {
            null
        }
    }

    fun computeDescriptor(bitmap: Bitmap): FloatArray {
        val cropped = scaleCenterCrop(bitmap, GRID_SIZE * 2)
        val tiny = Bitmap.createScaledBitmap(cropped, GRID_SIZE, GRID_SIZE, true)

        val luma = FloatArray(GRID_SIZE * GRID_SIZE)
        val rgDiff = FloatArray(GRID_SIZE * GRID_SIZE)
        var sumLuma = 0f

        for (y in 0 until GRID_SIZE) {
            for (x in 0 until GRID_SIZE) {
                val pixel = tiny.getPixel(x, y)
                val r = Color.red(pixel) / 255f
                val g = Color.green(pixel) / 255f
                val b = Color.blue(pixel) / 255f
                val l = 0.299f * r + 0.587f * g + 0.114f * b
                val idx = y * GRID_SIZE + x
                luma[idx] = l
                rgDiff[idx] = r - b
                sumLuma += l
            }
        }

        val meanLuma = sumLuma / luma.size
        // Zero-mean normalized vector combines structure (luma) and coarse chrominance
        val vector = FloatArray(luma.size + rgDiff.size)
        var normSq = 0f
        for (i in luma.indices) {
            val v = luma[i] - meanLuma
            vector[i] = v
            normSq += v * v
        }
        val chromaMean = rgDiff.average().toFloat()
        for (i in rgDiff.indices) {
            val v = (rgDiff[i] - chromaMean) * 0.6f
            vector[luma.size + i] = v
            normSq += v * v
        }

        val norm = sqrt(normSq)
        if (norm > 1e-6f) {
            for (i in vector.indices) {
                vector[i] /= norm
            }
        }
        if (tiny != cropped) {
            tiny.recycle()
        }
        return vector
    }

    private fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        var dot = 0f
        for (i in a.indices) {
            dot += a[i] * b[i]
        }
        return dot
    }

    private fun encodeDescriptor(vector: FloatArray): String =
        vector.joinToString(",") { String.format(java.util.Locale.US, "%.4f", it) }

    private fun decodeDescriptor(encoded: String): FloatArray? {
        if (encoded.isBlank()) return null
        return try {
            val parts = encoded.split(",")
            FloatArray(parts.size) { parts[it].toFloat() }
        } catch (_: Exception) {
            null
        }
    }

    private fun scaleCenterCrop(source: Bitmap, targetSize: Int): Bitmap {
        val side = min(source.width, source.height).coerceAtLeast(1)
        val xOffset = ((source.width - side) / 2).coerceAtLeast(0)
        val yOffset = ((source.height - side) / 2).coerceAtLeast(0)
        val square = if (source.width == source.height && abs(source.width - targetSize) <= 2) {
            source
        } else {
            Bitmap.createBitmap(source, xOffset, yOffset, side, side)
        }
        return if (square.width == targetSize && square.height == targetSize) {
            square
        } else {
            Bitmap.createScaledBitmap(square, targetSize, targetSize, true)
        }
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
            sample *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
    }

    private fun getFacesDirectory(context: Context): File {
        val dir = File(context.applicationContext.filesDir, FACES_DIR)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    private fun verifyInsideDirectory(baseDir: File, target: File) {
        val baseCanonical = baseDir.canonicalPath
        val targetCanonical = target.canonicalPath
        require(targetCanonical.startsWith(baseCanonical + File.separator)) {
            "Invalid destination path"
        }
    }
}
