package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.media.CamcorderProfile
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn as AndroidxOptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.SiteOptions
import com.example.ui.theme.*
import com.example.ui.viewmodel.SurveillanceViewModel
import com.example.vision.LocalFaceMatcher
import com.example.vision.ModelDownloadState
import com.example.vision.OpenCvFaceEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

private const val FACE_ANALYSIS_INTERVAL_MS = 500L // ~2 frames per second
private const val UNKNOWN_ALERT_COOLDOWN_MS = 60_000L // 1 minute cooldown
private const val UNKNOWN_RECORD_DURATION_MS = 30_000L // 30 seconds silent clip

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneCameraMonitorScreen(
    viewModel: SurveillanceViewModel,
    initialSite: String,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    val persons by viewModel.persons.collectAsStateWithLifecycle()
    val cameras by viewModel.cameras.collectAsStateWithLifecycle()
    val residentsWithFaces by viewModel.residentsWithFaces.collectAsStateWithLifecycle()
    val modelState by viewModel.modelDownloadState.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val availableSites = remember(cameras, persons) {
        val set = LinkedHashSet<String>()
        set.addAll(SiteOptions.defaultSites)
        cameras.forEach { if (it.siteName.isNotBlank()) set.add(it.siteName) }
        persons.forEach { set.addAll(it.forbiddenSitesList()) }
        set.toList()
    }

    var selectedSite by remember {
        mutableStateOf(initialSite.ifBlank { availableSites.firstOrNull() ?: "Entrada" })
    }
    var siteMenuExpanded by remember { mutableStateOf(false) }
    var useFrontCamera by remember { mutableStateOf(true) }
    var statusText by remember { mutableStateOf("Monitorização ativa (~2 fps • limiar 0.363)") }
    var isRecordingUnknown by remember { mutableStateOf(false) }

    val forbiddenAtSite = remember(persons, selectedSite) {
        persons.filter { it.isForbiddenAt(selectedSite) && it.faceDescriptor.isNotBlank() }
    }

    val latestForbidden by rememberUpdatedState(forbiddenAtSite)
    val latestResidents by rememberUpdatedState(residentsWithFaces)
    val latestSite by rememberUpdatedState(selectedSite)
    val latestModelState by rememberUpdatedState(modelState)

    val lastAnalysisMs = remember { AtomicLong(0L) }
    val lastForbiddenAlertMs = remember { AtomicLong(0L) }
    val lastUnknownAlertMs = remember { AtomicLong(0L) }
    val isRecordingFlag = remember { AtomicBoolean(false) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    var videoCaptureRef by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var activeRecordingRef by remember { mutableStateOf<Recording?>(null) }
    var autoStopJobRef by remember { mutableStateOf<Job?>(null) }

    fun startSilentUnknownRecording(bestSimilarity: Float, siteAtTrigger: String) {
        val videoCapture = videoCaptureRef
        if (videoCapture == null) {
            statusText = "Cara desconhecida detetada (gravação indisponível nesta lente)."
            isRecordingFlag.set(false)
            return
        }

        val fileName = "unknown_${System.currentTimeMillis()}.mp4"
        val outputFile = File(context.cacheDir, fileName)
        val outputOptions = FileOutputOptions.Builder(outputFile).build()
        val savedPhoneCamId = cameras.firstOrNull { it.isPhoneCamera }?.id ?: 0L

        isRecordingUnknown = true
        statusText = "Desconhecido detetado! A gravar 30s sem áudio..."

        // Prepare recording WITHOUT calling .withAudioEnabled() so no audio track / RECORD_AUDIO is used
        val pendingRecording = videoCapture.output.prepareRecording(context, outputOptions)
        val recording = pendingRecording.start(ContextCompat.getMainExecutor(context)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> {
                    statusText = "A gravar alerta silencioso (30s)..."
                }
                is VideoRecordEvent.Finalize -> {
                    autoStopJobRef?.cancel()
                    autoStopJobRef = null
                    activeRecordingRef = null
                    isRecordingUnknown = false
                    isRecordingFlag.set(false)

                    if (event.hasError()) {
                        runCatching { outputFile.delete() }
                        statusText = "Erro ao gravar vídeo do alerta (${event.error})."
                    } else {
                        statusText = "A enviar vídeo para o Supabase..."
                        coroutineScope.launch {
                            val result = viewModel.uploadUnknownFaceVideoAndRecordEvent(
                                cameraId = savedPhoneCamId,
                                cameraName = "Câmara do Telefone",
                                siteName = siteAtTrigger,
                                bestSimilarity = bestSimilarity,
                                videoFile = outputFile
                            )
                            statusText = result.getOrElse { it.message ?: "Erro ao enviar vídeo." }
                        }
                    }
                }
            }
        }

        activeRecordingRef = recording
        autoStopJobRef?.cancel()
        autoStopJobRef = coroutineScope.launch {
            var remaining = (UNKNOWN_RECORD_DURATION_MS / 1000L).toInt()
            while (remaining > 0 && isRecordingFlag.get()) {
                statusText = "Cara desconhecida — a gravar sem áudio (${remaining}s)"
                delay(1000L)
                remaining--
            }
            if (isRecordingFlag.get()) {
                runCatching { recording.stop() }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            autoStopJobRef?.cancel()
            runCatching { activeRecordingRef?.stop() }
            analysisExecutor.shutdown()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Voltar",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Column {
                    Text(
                        text = "Câmara do Telefone",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "OpenCV YuNet + SFace (~2 fps • sem áudio)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(
                onClick = { if (!isRecordingUnknown) useFrontCamera = !useFrontCamera },
                modifier = Modifier.testTag("switch_phone_camera_lens")
            ) {
                Icon(
                    Icons.Outlined.Cameraswitch,
                    contentDescription = "Trocar câmara",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Site selector
        ExposedDropdownMenuBox(
            expanded = siteMenuExpanded,
            onExpandedChange = { siteMenuExpanded = !siteMenuExpanded }
        ) {
            OutlinedTextField(
                value = selectedSite,
                onValueChange = {},
                readOnly = true,
                label = { Text("Em que sítio está esta câmara?") },
                leadingIcon = {
                    Icon(
                        Icons.Outlined.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = siteMenuExpanded) },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    .testTag("phone_camera_site_selector")
            )
            ExposedDropdownMenu(
                expanded = siteMenuExpanded,
                onDismissRequest = { siteMenuExpanded = false },
                modifier = Modifier.background(MaterialTheme.colorScheme.surface)
            ) {
                availableSites.forEach { site ->
                    DropdownMenuItem(
                        text = { Text(site, color = MaterialTheme.colorScheme.onSurface) },
                        onClick = {
                            selectedSite = site
                            siteMenuExpanded = false
                        }
                    )
                }
            }
        }

        // Status info card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(14.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            border = BorderStroke(
                1.dp,
                when {
                    isRecordingUnknown -> MaterialTheme.colorScheme.error
                    modelState is ModelDownloadState.Ready -> SecurityGreen.copy(alpha = 0.5f)
                    forbiddenAtSite.isNotEmpty() -> SecurityGold.copy(alpha = 0.5f)
                    else -> MaterialTheme.colorScheme.outlineVariant
                }
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = when {
                        isRecordingUnknown -> Icons.Outlined.FiberManualRecord
                        modelState is ModelDownloadState.Ready -> Icons.Outlined.Shield
                        else -> Icons.Outlined.Info
                    },
                    contentDescription = null,
                    tint = when {
                        isRecordingUnknown -> MaterialTheme.colorScheme.error
                        modelState is ModelDownloadState.Ready -> SecurityGreen
                        else -> MaterialTheme.colorScheme.primary
                    }
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (val ms = modelState) {
                            is ModelDownloadState.Downloading -> "A descarregar ${ms.modelName} (${ms.progressPercent}%)"
                            is ModelDownloadState.Error -> "Erro nos modelos faciais — toque em Moradores"
                            is ModelDownloadState.Ready -> "${residentsWithFaces.size} morador(es) • ${forbiddenAtSite.size} proibido(s) em $selectedSite"
                            ModelDownloadState.Idle -> "A preparar modelos OpenCV..."
                        },
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = statusText,
                        color = if (isRecordingUnknown) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        // CameraX Preview + Analysis + Silent VideoCapture area
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center
        ) {
            if (!hasCameraPermission) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        Icons.Outlined.VideocamOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Permissão de câmara necessária",
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Permita o acesso à câmara para reconhecer moradores e gravar alertas sem áudio.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.height(56.dp)
                    ) {
                        Text("Permitir Câmara", style = MaterialTheme.typography.labelLarge)
                    }
                }
            } else {
                var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

                LaunchedEffect(hasCameraPermission, useFrontCamera, previewViewRef) {
                    val previewView = previewViewRef ?: return@LaunchedEffect
                    val providerFuture = ProcessCameraProvider.getInstance(context)
                    providerFuture.addListener({
                        try {
                            val cameraProvider = providerFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.setSurfaceProvider(previewView.surfaceProvider)
                            }

                            val preferredSelector = if (useFrontCamera) {
                                CameraSelector.DEFAULT_FRONT_CAMERA
                            } else {
                                CameraSelector.DEFAULT_BACK_CAMERA
                            }
                            val selector = when {
                                cameraProvider.hasCamera(preferredSelector) -> preferredSelector
                                cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                                cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                                else -> {
                                    statusText = "Nenhuma câmara disponível neste dispositivo."
                                    return@addListener
                                }
                            }

                            val cameraInfo = cameraProvider.getCameraInfo(selector)
                            val videoCapture = createSupportedVideoCapture(cameraInfo)

                            val imageAnalysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                                .also { analysis ->
                                    analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                                        try {
                                            val now = System.currentTimeMillis()
                                            if (now - lastAnalysisMs.get() >= FACE_ANALYSIS_INTERVAL_MS) {
                                                lastAnalysisMs.set(now)
                                                val rotation = imageProxy.imageInfo.rotationDegrees
                                                val bmp = runCatching { imageProxy.toBitmap() }.getOrNull()

                                                if (bmp != null) {
                                                    try {
                                                        // 1) OpenCV YuNet + SFace recognition against Moradores (~2 fps)
                                                        if (latestModelState is ModelDownloadState.Ready) {
                                                            val result = OpenCvFaceEngine.analyzeFrame(
                                                                context = context,
                                                                bitmap = bmp,
                                                                rotationDegrees = rotation,
                                                                residents = latestResidents
                                                            )

                                                            if (result != null && result.detectedFacesCount > 0) {
                                                                if (result.matchedResidents.isNotEmpty() && result.unknownCount == 0) {
                                                                    val best = result.matchedResidents.maxByOrNull { it.similarity }!!
                                                                    if (!isRecordingFlag.get()) {
                                                                        coroutineScope.launch {
                                                                            statusText = "Reconhecido: ${best.residentName} (${String.format("%.2f", best.similarity)})"
                                                                        }
                                                                    }
                                                                } else if (result.unknownCount > 0) {
                                                                    val canAlert = now - lastUnknownAlertMs.get() >= UNKNOWN_ALERT_COOLDOWN_MS &&
                                                                        isRecordingFlag.compareAndSet(false, true)
                                                                    if (canAlert) {
                                                                        lastUnknownAlertMs.set(now)
                                                                        val siteSnapshot = latestSite
                                                                        val simSnapshot = result.bestUnknownSimilarity
                                                                        coroutineScope.launch {
                                                                            viewModel.onUnknownFaceAlertTriggered(
                                                                                cameraName = "Câmara do Telefone",
                                                                                siteName = siteSnapshot,
                                                                                bestSimilarity = simSnapshot
                                                                            )
                                                                            startSilentUnknownRecording(simSnapshot, siteSnapshot)
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }

                                                        // 2) Keep existing forbidden-sites recognition active
                                                        val candidates = latestForbidden
                                                        if (candidates.isNotEmpty()) {
                                                            val match = LocalFaceMatcher.matchFrameAgainstPersons(bmp, candidates)
                                                            if (match != null && now - lastForbiddenAlertMs.get() >= 8000L) {
                                                                lastForbiddenAlertMs.set(now)
                                                                coroutineScope.launch {
                                                                    statusText = "Detetado: ${match.person.name} (${String.format("%.0f", match.confidencePercent)}%)"
                                                                }
                                                                viewModel.onForbiddenPersonRecognized(
                                                                    person = match.person,
                                                                    cameraName = "Câmara do Telefone",
                                                                    cameraId = 0L,
                                                                    siteName = latestSite,
                                                                    confidence = match.confidencePercent
                                                                )
                                                            }
                                                        }
                                                    } finally {
                                                        if (!bmp.isRecycled) bmp.recycle()
                                                    }
                                                }
                                            }
                                        } finally {
                                            imageProxy.close()
                                        }
                                    }
                                }

                            cameraProvider.unbindAll()
                            if (videoCapture != null) {
                                try {
                                    cameraProvider.bindToLifecycle(
                                        lifecycleOwner,
                                        selector,
                                        preview,
                                        imageAnalysis,
                                        videoCapture
                                    )
                                    videoCaptureRef = videoCapture
                                } catch (_: Exception) {
                                    // Fallback for devices that cannot run all 3 use cases concurrently
                                    videoCaptureRef = null
                                    cameraProvider.bindToLifecycle(
                                        lifecycleOwner,
                                        selector,
                                        preview,
                                        imageAnalysis
                                    )
                                    statusText = "Monitorização ativa (gravação simultânea não suportada nesta lente)."
                                }
                            } else {
                                videoCaptureRef = null
                                cameraProvider.bindToLifecycle(
                                    lifecycleOwner,
                                    selector,
                                    preview,
                                    imageAnalysis
                                )
                                statusText = "Monitorização ativa (sem perfis de vídeo neste dispositivo/emulador)."
                            }
                        } catch (_: Exception) {
                            statusText = "Não foi possível iniciar a câmara neste dispositivo."
                        }
                    }, ContextCompat.getMainExecutor(context))
                }

                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            previewViewRef = this
                        }
                    }
                )
            }
        }

        Button(
            onClick = {
                viewModel.savePhoneCamera(selectedSite)
                statusText = "Câmara do telefone guardada em '$selectedSite'."
            },
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .testTag("save_phone_camera_button")
        ) {
            Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Guardar Câmara do Telefone neste Sítio", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@AndroidxOptIn(ExperimentalCamera2Interop::class)
private fun hasAnySupportedVideoProfile(cameraInfo: CameraInfo): Boolean {
    val cameraIdStr = runCatching { Camera2CameraInfo.from(cameraInfo).cameraId }.getOrNull()
        ?: return true
    val qualities = intArrayOf(
        CamcorderProfile.QUALITY_HIGH,
        CamcorderProfile.QUALITY_1080P,
        CamcorderProfile.QUALITY_720P,
        CamcorderProfile.QUALITY_480P,
        CamcorderProfile.QUALITY_LOW,
        CamcorderProfile.QUALITY_CIF,
        CamcorderProfile.QUALITY_QCIF
    )
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        qualities.any { q ->
            runCatching {
                CamcorderProfile.getAll(cameraIdStr, q)?.videoProfiles?.isNotEmpty() == true
            }.getOrDefault(false)
        }
    } else {
        val cameraIdInt = cameraIdStr.toIntOrNull() ?: return true
        qualities.any { q ->
            runCatching { CamcorderProfile.hasProfile(cameraIdInt, q) }.getOrDefault(false)
        }
    }
}

private fun createSupportedVideoCapture(cameraInfo: CameraInfo): VideoCapture<Recorder>? {
    if (!hasAnySupportedVideoProfile(cameraInfo)) return null
    val supportedQualities = runCatching {
        Recorder.getVideoCapabilities(cameraInfo).getSupportedQualities(DynamicRange.SDR)
    }.getOrDefault(emptyList())
    if (supportedQualities.isEmpty()) return null

    val qualitySelector = QualitySelector.fromOrderedList(
        listOf(Quality.HD, Quality.SD, Quality.LOWEST),
        FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
    )
    val recorder = Recorder.Builder()
        .setQualitySelector(qualitySelector)
        .build()
    return VideoCapture.withOutput(recorder)
}
