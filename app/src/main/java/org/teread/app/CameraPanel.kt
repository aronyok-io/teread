package org.teread.app

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.TorchState
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import org.teread.core.Scan

private data class LiveScan(val result: Scan, val width: Int, val height: Int)

@Composable
internal fun CameraPanel(
    language: OcrLanguage,
    recognizer: Recognizer,
    busy: Boolean,
    onCapture: (Bitmap) -> Unit,
    onImport: () -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val error by rememberUpdatedState(onError)
    val capture by rememberUpdatedState(onCapture)
    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS)
            setImageAnalysisBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
        }
    }
    val preview = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            this.controller = controller
        }
    }
    val main = remember { ContextCompat.getMainExecutor(context) }
    val worker = remember { Executors.newSingleThreadExecutor() }
    val takingPhoto = remember { AtomicBoolean(false) }
    var capturing by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var flashAvailable by remember { mutableStateOf(false) }
    var torch by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var maxZoom by remember { mutableFloatStateOf(1f) }
    var live by remember(language) { mutableStateOf<LiveScan?>(null) }

    DisposableEffect(owner, controller) {
        val streamObserver = androidx.lifecycle.Observer<PreviewView.StreamState> {
            ready = it == PreviewView.StreamState.STREAMING
        }
        val zoomObserver = androidx.lifecycle.Observer<androidx.camera.core.ZoomState> {
            if (zoom != it.zoomRatio) live = null
            zoom = it.zoomRatio
            maxZoom = it.maxZoomRatio
        }
        val torchObserver = androidx.lifecycle.Observer<Int> {
            torch = it == TorchState.ON
        }
        try {
            controller.bindToLifecycle(owner)
            preview.previewStreamState.observe(owner, streamObserver)
            controller.zoomState.observe(owner, zoomObserver)
            controller.torchState.observe(owner, torchObserver)
        } catch (_: RuntimeException) {
            error("Camera unavailable. You can still import an image.")
        }
        onDispose {
            preview.previewStreamState.removeObserver(streamObserver)
            controller.zoomState.removeObserver(zoomObserver)
            controller.torchState.removeObserver(torchObserver)
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            worker.shutdown()
        }
    }

    LaunchedEffect(ready) {
        flashAvailable = ready && controller.cameraInfo?.hasFlashUnit() == true
    }

    DisposableEffect(controller, language, busy, worker) {
        val active = AtomicBoolean(true)
        var lastScan = -1_000L
        var failed = false
        if (!busy) controller.setImageAnalysisAnalyzer(worker) { frame ->
            try {
                val now = SystemClock.elapsedRealtime()
                if (active.get() && !takingPhoto.get() && !failed && now - lastScan >= 900) {
                    lastScan = now
                    val bitmap = frame.uprightBitmap(960)
                    val scan = try {
                        LiveScan(recognizer.scan(bitmap, language), bitmap.width, bitmap.height)
                    } finally {
                        bitmap.recycle()
                    }
                    main.execute { if (active.get() && !takingPhoto.get()) live = scan }
                }
            } catch (_: Exception) {
                failed = true
                main.execute { if (active.get()) error("Live scan unavailable. Try a still photo or import an image.") }
            } catch (_: UnsatisfiedLinkError) {
                failed = true
                main.execute { if (active.get()) error("OCR is unavailable on this device.") }
            } finally {
                frame.close()
            }
        }
        onDispose {
            active.set(false)
            controller.clearImageAnalysisAnalyzer()
        }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF101717))) {
        AndroidView(factory = { preview }, modifier = Modifier.matchParentSize())
        val scan = live.takeIf { ready && !capturing && !busy }
        if (scan != null) {
            Canvas(Modifier.matchParentSize()) {
                val scale = max(size.width / scan.width, size.height / scan.height)
                val left = (size.width - scan.width * scale) / 2
                val top = (size.height - scan.height * scale) / 2
                scan.result.words.forEach { word ->
                    val rect = word.bounds
                    drawRect(
                        Color(0xFFA6E9C9).copy(alpha = 0.8f),
                        Offset(left + rect.left * scale, top + rect.top * scale),
                        Size((rect.right - rect.left) * scale, (rect.bottom - rect.top) * scale),
                        style = Stroke(1.dp.toPx()),
                    )
                }
            }
        }
        if (flashAvailable) FilledTonalButton(
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
            onClick = { controller.enableTorch(!torch) },
        ) { Text(if (torch) "Flash on" else "Flash off") }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .background(Color(0xEE101717), RoundedCornerShape(24.dp)).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val status = when {
                capturing -> "Capturing…"
                !ready -> "Waiting for camera"
                scan?.result?.code != null -> "${scan?.result?.code?.format} detected"
                scan?.result?.words?.isNotEmpty() == true -> "Text detected"
                else -> "Point the camera at text or a code"
            }
            Text(status, color = Color.White)
            if (maxZoom > 1f) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1f, 2f, 4f).filter { it <= maxZoom }.forEach { ratio ->
                        FilterChip(
                            selected = kotlin.math.abs(zoom - ratio) < 0.05f,
                            onClick = { controller.setZoomRatio(ratio) },
                            label = { Text("${ratio.toInt()}×") },
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = onImport, enabled = !capturing && !busy) { Text("Import") }
                Button(
                    modifier = Modifier.size(62.dp).border(2.dp, Color(0xFFA6E9C9), CircleShape)
                        .padding(5.dp).semantics { contentDescription = "Capture scan" },
                    shape = CircleShape,
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFA6E9C9)),
                    enabled = ready && !capturing && !busy,
                    onClick = {
                        capturing = true
                        takingPhoto.set(true)
                        try {
                            controller.takePicture(worker, object : ImageCapture.OnImageCapturedCallback() {
                                override fun onCaptureSuccess(image: ImageProxy) {
                                    try {
                                        val bitmap = image.uprightBitmap(2560)
                                        main.execute {
                                            takingPhoto.set(false)
                                            capturing = false
                                            capture(bitmap)
                                        }
                                    } catch (_: RuntimeException) {
                                        onError(ImageCaptureException(ImageCapture.ERROR_UNKNOWN, "Image unavailable", null))
                                    } finally {
                                        image.close()
                                    }
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    main.execute {
                                        takingPhoto.set(false)
                                        capturing = false
                                        error("Couldn’t capture the image. Try again.")
                                    }
                                }
                            })
                        } catch (_: RuntimeException) {
                            takingPhoto.set(false)
                            capturing = false
                            error("Couldn’t capture the image. Try again.")
                        }
                    },
                ) {}
            }
        }
    }
}
