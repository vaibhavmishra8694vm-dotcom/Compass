package com.compass.app.ui.ar

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.compass.app.utils.AppErrorReporter
import com.compass.app.utils.ArProjectionUtils
import com.compass.app.utils.PermissionManager

/**
 * Lifecycle-aware CameraX preview surface that binds ONLY [Preview] (zero frame capture,
 * recording, or image analysis), binds once per active lifecycle session, and explicitly
 * unbinds when the screen is not visible or disposed.
 */
@Composable
internal fun CameraXPreviewSurface(
    onCameraBound: (Camera) -> Unit,
    onCameraUnavailable: (String?) -> Unit,
    modifier: Modifier = Modifier,
    onPreviewAttached: ((Preview) -> Unit)? = null,
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember(context) {
        runCatching {
            PreviewView(context).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            }
        }.onFailure { err ->
            AppErrorReporter.recordError("CameraPreviewView", err)
        }.getOrNull()
    }

    if (previewView == null) {
        LaunchedEffect(Unit) {
            onCameraUnavailable("PreviewView unavailable")
        }
        return
    }

    DisposableEffect(appContext, lifecycleOwner, previewView) {
        if (!PermissionManager.canAccessCameraHardware(appContext)) {
            onDispose { }
        } else {
            var cameraProvider: ProcessCameraProvider? = null
            var isBound = false
            var disposed = false

            fun bindPreviewOnce(provider: ProcessCameraProvider) {
                if (disposed || isBound) return
                if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    return
                }
                if (!PermissionManager.canAccessCameraHardware(appContext)) return

                try {
                    val selector = CameraSelector.DEFAULT_BACK_CAMERA
                    if (!provider.hasCamera(selector)) {
                        onCameraUnavailable("Back camera not found")
                        return
                    }
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    provider.unbindAll()
                    val camera = provider.bindToLifecycle(lifecycleOwner, selector, preview)
                    isBound = true
                    onPreviewAttached?.invoke(preview)
                    onCameraBound(camera)
                } catch (err: Throwable) {
                    isBound = false
                    val detail = AppErrorReporter.recordError("CameraBind", err)
                    onCameraUnavailable(detail)
                }
            }

            fun unbindPreview(provider: ProcessCameraProvider?) {
                if (provider == null) return
                try {
                    if (isBound) {
                        isBound = false
                        provider.unbindAll()
                    }
                } catch (err: Throwable) {
                    AppErrorReporter.recordError("CameraUnbind", err)
                }
            }

            val observer = LifecycleEventObserver { _, event ->
                val provider = cameraProvider ?: return@LifecycleEventObserver
                when (event) {
                    Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> bindPreviewOnce(provider)
                    Lifecycle.Event.ON_STOP -> unbindPreview(provider)
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)

            try {
                val mainExecutor = ContextCompat.getMainExecutor(appContext)
                val providerFuture = ProcessCameraProvider.getInstance(appContext)
                providerFuture.addListener(
                    {
                        if (disposed) return@addListener
                        try {
                            val provider = providerFuture.get()
                            cameraProvider = provider
                            bindPreviewOnce(provider)
                        } catch (err: Throwable) {
                            val detail = AppErrorReporter.recordError("CameraProviderGet", err)
                            onCameraUnavailable(detail)
                        }
                    },
                    mainExecutor,
                )
            } catch (err: Throwable) {
                val detail = AppErrorReporter.recordError("CameraProviderInit", err)
                onCameraUnavailable(detail)
            }

            onDispose {
                disposed = true
                runCatching { lifecycleOwner.lifecycle.removeObserver(observer) }
                runCatching { cameraProvider?.unbindAll() }
                isBound = false
            }
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier,
    )
}

@OptIn(ExperimentalCamera2Interop::class)
internal fun extractCameraFovDegrees(
    camera: Camera,
    viewWidthPx: Float,
    viewHeightPx: Float,
    context: Context? = null,
    preview: Preview? = null,
): Pair<Float, Float> {
    return try {
        val camera2Info = Camera2CameraInfo.from(camera.cameraInfo)
        val focalLengths = camera2Info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
        val physicalSize = camera2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        val pixelArray = camera2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
        val activeArray = camera2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
        val sensorOrientation = camera2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
        val focalMm = focalLengths?.firstOrNull() ?: 0f
        var widthMm = physicalSize?.width ?: 0f
        var heightMm = physicalSize?.height ?: 0f
        if (pixelArray != null && activeArray != null && pixelArray.width > 0 && pixelArray.height > 0) {
            val activeWRatio = (activeArray.width().toFloat() / pixelArray.width.toFloat()).coerceIn(0.5f, 1.0f)
            val activeHRatio = (activeArray.height().toFloat() / pixelArray.height.toFloat()).coerceIn(0.5f, 1.0f)
            widthMm *= activeWRatio
            heightMm *= activeHRatio
        }
        val displayRot = runCatching {
            val dm = context?.applicationContext?.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            when (dm?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation) {
                Surface.ROTATION_90 -> 90
                Surface.ROTATION_180 -> 180
                Surface.ROTATION_270 -> 270
                else -> 0
            }
        }.getOrDefault(0)
        val zoomRatio = runCatching {
            camera.cameraInfo.zoomState.value?.zoomRatio
        }.getOrNull()?.takeIf { it.isFinite() && it > 0f } ?: 1f
        val streamAspect = runCatching {
            preview?.resolutionInfo?.let { info ->
                val rect = info.cropRect
                val rawW = if (rect.width() > 0) rect.width().toFloat() else info.resolution.width.toFloat()
                val rawH = if (rect.height() > 0) rect.height().toFloat() else info.resolution.height.toFloat()
                if (rawW > 0f && rawH > 0f) {
                    val rot = ((info.rotationDegrees % 360) + 360) % 360
                    if (rot == 90 || rot == 270) rawH / rawW else rawW / rawH
                } else {
                    null
                }
            }
        }.getOrNull()
        ArProjectionUtils.computeEffectiveFovDegrees(
            sensorWidthMm = widthMm,
            sensorHeightMm = heightMm,
            focalLengthMm = focalMm,
            viewWidthPx = viewWidthPx,
            viewHeightPx = viewHeightPx,
            sensorOrientationDeg = sensorOrientation,
            displayRotationDeg = displayRot,
            zoomRatio = zoomRatio,
            streamAspect = streamAspect,
        )
    } catch (err: Exception) {
        AppErrorReporter.recordError("ArCameraFov", err)
        ArProjectionUtils.DEFAULT_HORIZONTAL_FOV_DEG to ArProjectionUtils.DEFAULT_VERTICAL_FOV_DEG
    }
}

@Composable
internal fun ArStatusPromptCard(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    rationale: String?,
    buttonLabel: String?,
    onAction: (() -> Unit)?,
    isOutlinedAction: Boolean,
    testTagPrefix: String,
    modifier: Modifier = Modifier,
) {
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .testTag("${testTagPrefix}_card"),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                }

                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )

                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }

                if (!rationale.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Text(
                            text = rationale,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("ar_camera_rationale_text"),
                        )
                    }
                }

                if (buttonLabel != null && onAction != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    if (isOutlinedAction) {
                        FilledTonalButton(
                            onClick = onAction,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("${testTagPrefix}_button"),
                            shape = CircleShape,
                        ) {
                            Text(text = buttonLabel)
                        }
                    } else {
                        Button(
                            onClick = onAction,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("${testTagPrefix}_button"),
                            shape = CircleShape,
                        ) {
                            Text(text = buttonLabel)
                        }
                    }
                }
            }
        }
    }
}
