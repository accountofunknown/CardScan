package com.cardscan.app.ui.components

import android.content.Context
import android.net.Uri
import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cardscan.app.ui.theme.CardScanThemeTokens
import com.cardscan.app.ui.theme.MonoSmallStyle
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

private val ReticleEmerald = Color(0xFF7BD8B1)
private val ReticlePausedAmber = Color(0xFFF59E0B)
private val TorchActiveAmber = Color(0xFFD97707)
private val ViewportControlSurface = Color(0xFF232C27)

@Composable
fun CameraScannerViewport(
    isScanning: Boolean,
    continuousMode: Boolean,
    highContrastReticle: Boolean,
    torchEnabled: Boolean,
    zoomLevel: Float,
    onToggleScanning: () -> Unit,
    onToggleTorch: () -> Unit,
    onCycleZoom: () -> Unit,
    onPickPhoto: () -> Unit,
    onBarcodeDetected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = CardScanThemeTokens.semantic
    val latestContinuous by rememberUpdatedState(continuousMode)
    val latestOnToggleScanning by rememberUpdatedState(onToggleScanning)
    val latestOnBarcodeDetected by rememberUpdatedState(onBarcodeDetected)

    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    val recentScanTimes = remember { mutableMapOf<String, Long>() }

    LaunchedEffect(boundCamera, torchEnabled) {
        boundCamera?.cameraControl?.enableTorch(torchEnabled)
    }

    LaunchedEffect(boundCamera, zoomLevel) {
        val maxZoom = boundCamera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 3f
        boundCamera?.cameraControl?.setZoomRatio(zoomLevel.coerceIn(1f, maxZoom))
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(268.dp),
        shape = RoundedCornerShape(12.dp),
        color = semantic.scannerViewport,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (isScanning) {
                LiveCameraPreview(
                    onCameraBound = { boundCamera = it },
                    onBarcodeRaw = { rawValue ->
                        val now = System.currentTimeMillis()
                        val cooldownMs = 3500L
                        val lastTime = recentScanTimes[rawValue] ?: 0L
                        if (now - lastTime > cooldownMs) {
                            recentScanTimes[rawValue] = now
                            if (recentScanTimes.size > 64) {
                                recentScanTimes.entries.removeAll { now - it.value > 60_000L }
                            }
                            latestOnBarcodeDetected(rawValue)
                            if (!latestContinuous) {
                                latestOnToggleScanning()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                DisposableEffect(Unit) {
                    boundCamera = null
                    onDispose { }
                }
            }

            // Top HUD bar (status pill + zoom readout)
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.56f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (isScanning) ReticleEmerald else ReticlePausedAmber),
                        )
                        val modeLabel = if (continuousMode) "CONTINUOUS" else "SINGLE-SHOT"
                        val stateLabel = if (isScanning) "LIVE" else "PAUSED"
                        Text(
                            text = "$stateLabel · $modeLabel",
                            style = MonoSmallStyle,
                            color = Color.White.copy(alpha = 0.92f),
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.56f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                ) {
                    Text(
                        text = if (isScanning) "${zoomLevel.toInt()}x" else "READY",
                        style = MonoSmallStyle,
                        color = if (isScanning) ReticleEmerald else Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            // Center Reticle Frame
            val reticleWidth = if (highContrastReticle) 2.dp else 1.25.dp
            val reticleColor = when {
                isScanning && highContrastReticle -> ReticleEmerald
                isScanning -> ReticleEmerald.copy(alpha = 0.72f)
                highContrastReticle -> ReticleEmerald.copy(alpha = 0.65f)
                else -> Color.White.copy(alpha = 0.4f)
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 48.dp, start = 36.dp, end = 36.dp)
                    .fillMaxWidth()
                    .height(142.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(
                        width = reticleWidth,
                        color = reticleColor,
                        shape = RoundedCornerShape(10.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (!isScanning) {
                    Text(
                        text = "Align barcode or QR inside frame",
                        style = MonoSmallStyle,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                } else {
                    AnimatedScanLine(
                        highContrast = highContrastReticle,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }
            }

            // Bottom Control Row inside Viewport
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onToggleScanning,
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isScanning) ViewportControlSurface else MaterialTheme.colorScheme.primary,
                        contentColor = if (isScanning) Color.White else MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Icon(
                        imageVector = if (isScanning) Icons.Default.Pause else Icons.Default.CameraAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (isScanning) "  Pause Scan" else "  Start Scan",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                if (isScanning) {
                    Surface(
                        onClick = onCycleZoom,
                        shape = RoundedCornerShape(8.dp),
                        color = ViewportControlSurface,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                        modifier = Modifier.height(42.dp),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${zoomLevel.toInt()}x",
                                style = MonoSmallStyle,
                                color = Color.White,
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isScanning && torchEnabled) TorchActiveAmber else ViewportControlSurface,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = if (isScanning) 0.16f else 0.08f)),
                ) {
                    IconButton(
                        onClick = onToggleTorch,
                        enabled = isScanning,
                        modifier = Modifier.size(42.dp),
                    ) {
                        Icon(
                            imageVector = if (isScanning && torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                            contentDescription = "Toggle flashlight",
                            tint = Color.White.copy(alpha = if (isScanning) 1f else 0.42f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ViewportControlSurface,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                ) {
                    IconButton(
                        onClick = onPickPhoto,
                        modifier = Modifier.size(42.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = "Scan from photo",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
private fun LiveCameraPreview(
    onCameraBound: (Camera) -> Unit,
    onBarcodeRaw: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnBarcodeRaw by rememberUpdatedState(onBarcodeRaw)
    val latestOnCameraBound by rememberUpdatedState(onCameraBound)

    val executor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
        BarcodeScanning.getClient(options)
    }
    var activeProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    val isDisposed = remember { AtomicBoolean(false) }

    DisposableEffect(Unit) {
        onDispose {
            isDisposed.set(true)
            runCatching { activeProvider?.unbindAll() }
            runCatching { executor.execute { runCatching { scanner.close() } } }
            executor.shutdown()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val previewView = PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            }
            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
            cameraProviderFuture.addListener(
                {
                    if (isDisposed.get()) return@addListener
                    val cameraProvider = runCatching { cameraProviderFuture.get() }.getOrNull() ?: return@addListener
                    if (isDisposed.get()) return@addListener
                    activeProvider = cameraProvider

                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val resolutionSelector = ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                Size(640, 480),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                            )
                        )
                        .build()

                    val analysis = ImageAnalysis.Builder()
                        .setResolutionSelector(resolutionSelector)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()

                    var lastAnalyzedMs = 0L
                    analysis.setAnalyzer(executor) { imageProxy ->
                        if (isDisposed.get()) {
                            imageProxy.close()
                            return@setAnalyzer
                        }
                        val now = System.currentTimeMillis()
                        if (now - lastAnalyzedMs < 120L) {
                            imageProxy.close()
                            return@setAnalyzer
                        }
                        lastAnalyzedMs = now
                        val mediaImage = imageProxy.image
                        if (mediaImage == null) {
                            imageProxy.close()
                            return@setAnalyzer
                        }
                        val inputImage = InputImage.fromMediaImage(
                            mediaImage,
                            imageProxy.imageInfo.rotationDegrees,
                        )
                        runCatching {
                            scanner.process(inputImage)
                                .addOnSuccessListener { barcodes ->
                                    if (!isDisposed.get()) {
                                        val code = barcodes.firstNotNullOfOrNull { it.rawValue?.takeIf(String::isNotBlank) }
                                        if (code != null) {
                                            latestOnBarcodeRaw(code)
                                        }
                                    }
                                }
                                .addOnCompleteListener {
                                    imageProxy.close()
                                }
                        }.onFailure {
                            imageProxy.close()
                        }
                    }

                    runCatching {
                        cameraProvider.unbindAll()
                        val camera = cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis,
                        )
                        latestOnCameraBound(camera)
                    }
                },
                ContextCompat.getMainExecutor(ctx),
            )
            previewView
        },
    )
}

/**
 * Decodes a barcode or QR code from a user-selected gallery photo using ML Kit offline.
 */
private val galleryDecodeExecutor = Executors.newSingleThreadExecutor()

fun scanBarcodeFromImageUri(
    context: Context,
    uri: Uri,
    onResult: (String?) -> Unit,
) {
    val appContext = context.applicationContext
    val mainExecutor = ContextCompat.getMainExecutor(appContext)
    galleryDecodeExecutor.execute {
        val image = runCatching { InputImage.fromFilePath(appContext, uri) }.getOrNull()
        if (image == null) {
            mainExecutor.execute { onResult(null) }
            return@execute
        }
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
        val scanner = BarcodeScanning.getClient(options)
        scanner.process(image)
            .addOnSuccessListener(mainExecutor) { barcodes ->
                val code = barcodes.firstNotNullOfOrNull { it.rawValue?.takeIf(String::isNotBlank) }
                onResult(code)
            }
            .addOnFailureListener(mainExecutor) {
                onResult(null)
            }
            .addOnCompleteListener {
                scanner.close()
            }
    }
}

@Composable
private fun AnimatedScanLine(
    highContrast: Boolean,
    modifier: Modifier = Modifier,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "scanLine")
    val offsetFraction by infiniteTransition.animateFloat(
        initialValue = 0.1f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "scanLineOffset",
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                translationY = 130.dp.toPx() * offsetFraction
            }
            .fillMaxWidth(0.9f)
            .height(if (highContrast) 2.5.dp else 1.5.dp)
            .background(if (highContrast) ReticleEmerald else ReticleEmerald.copy(alpha = 0.78f)),
    )
}
