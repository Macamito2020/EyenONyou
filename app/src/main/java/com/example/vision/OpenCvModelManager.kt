package com.example.vision

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

sealed interface ModelDownloadState {
    object Idle : ModelDownloadState
    data class Downloading(val modelName: String, val progressPercent: Int) : ModelDownloadState
    data class Ready(val yunetFile: File, val sfaceFile: File) : ModelDownloadState
    data class Error(val message: String) : ModelDownloadState
}

/**
 * Downloads and caches the OpenCV Zoo ONNX models (YuNet + SFace) locally on first launch.
 */
object OpenCvModelManager {
    const val YUNET_MODEL_URL =
        "https://media.githubusercontent.com/media/opencv/opencv_zoo/main/models/face_detection_yunet/face_detection_yunet_2023mar.onnx"
    const val SFACE_MODEL_URL =
        "https://media.githubusercontent.com/media/opencv/opencv_zoo/main/models/face_recognition_sface/face_recognition_sface_2021dec.onnx"

    private const val YUNET_FILE_NAME = "face_detection_yunet_2023mar.onnx"
    private const val SFACE_FILE_NAME = "face_recognition_sface_2021dec.onnx"

    // Sanity minimums to guard against truncated/HTML error downloads
    private const val MIN_YUNET_BYTES = 100_000L
    private const val MIN_SFACE_BYTES = 10_000_000L

    private val mutex = Mutex()
    private val httpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow<ModelDownloadState>(ModelDownloadState.Idle)
    val state: StateFlow<ModelDownloadState> = _state.asStateFlow()

    private fun modelsDir(context: Context): File =
        File(context.applicationContext.filesDir, "opencv_models").apply { mkdirs() }

    fun yunetFile(context: Context): File = File(modelsDir(context), YUNET_FILE_NAME)

    fun sfaceFile(context: Context): File = File(modelsDir(context), SFACE_FILE_NAME)

    fun areModelsReady(context: Context): Boolean {
        val yunet = yunetFile(context)
        val sface = sfaceFile(context)
        return yunet.exists() && yunet.length() >= MIN_YUNET_BYTES &&
            sface.exists() && sface.length() >= MIN_SFACE_BYTES
    }

    suspend fun ensureModelsReady(context: Context): Result<Pair<File, File>> = mutex.withLock {
        withContext(Dispatchers.IO) {
            val yunet = yunetFile(context)
            val sface = sfaceFile(context)

            if (areModelsReady(context)) {
                _state.value = ModelDownloadState.Ready(yunet, sface)
                return@withContext Result.success(yunet to sface)
            }

            try {
                if (!yunet.exists() || yunet.length() < MIN_YUNET_BYTES) {
                    downloadAtomically(
                        url = YUNET_MODEL_URL,
                        target = yunet,
                        minBytes = MIN_YUNET_BYTES,
                        label = "YuNet (deteção facial)"
                    )
                }

                if (!sface.exists() || sface.length() < MIN_SFACE_BYTES) {
                    downloadAtomically(
                        url = SFACE_MODEL_URL,
                        target = sface,
                        minBytes = MIN_SFACE_BYTES,
                        label = "SFace (reconhecimento facial)"
                    )
                }

                _state.value = ModelDownloadState.Ready(yunet, sface)
                Result.success(yunet to sface)
            } catch (e: Exception) {
                val msg = when {
                    e.message?.contains("Unable to resolve host", ignoreCase = true) == true ->
                        "Sem internet para descarregar os modelos faciais (YuNet/SFace)."
                    else -> e.message ?: "Falha ao descarregar os modelos faciais OpenCV."
                }
                _state.value = ModelDownloadState.Error(msg)
                Result.failure(Exception(msg, e))
            }
        }
    }

    private fun downloadAtomically(
        url: String,
        target: File,
        minBytes: Long,
        label: String
    ) {
        _state.value = ModelDownloadState.Downloading(label, 0)
        val tmpFile = File(target.parentFile, "${target.name}.tmp")
        if (tmpFile.exists()) tmpFile.delete()

        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/octet-stream")
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Erro HTTP ${response.code} ao descarregar $label.")
            }
            val body = response.body ?: throw IllegalStateException("Resposta vazia ao descarregar $label.")
            val totalBytes = body.contentLength()

            var downloaded = 0L
            var lastReportedPct = -1

            body.byteStream().use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0L) {
                            val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastReportedPct) {
                                lastReportedPct = pct
                                _state.value = ModelDownloadState.Downloading(label, pct)
                            }
                        }
                    }
                    output.flush()
                }
            }

            if (downloaded < minBytes) {
                tmpFile.delete()
                throw IllegalStateException("Ficheiro incompleto ao descarregar $label ($downloaded bytes).")
            }
        }

        if (target.exists()) target.delete()
        if (!tmpFile.renameTo(target)) {
            tmpFile.copyTo(target, overwrite = true)
            tmpFile.delete()
        }
        _state.value = ModelDownloadState.Downloading(label, 100)
    }
}
