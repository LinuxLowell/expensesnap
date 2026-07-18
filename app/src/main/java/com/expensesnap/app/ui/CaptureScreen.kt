package com.expensesnap.app.ui

import android.content.Context
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.expensesnap.app.logic.ImageQualityValidator
import com.expensesnap.app.logic.QualityFailure
import com.expensesnap.app.logic.QualityResult
import com.expensesnap.app.logic.loadGrayImage
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

private const val TAG = "CaptureScreen"

/**
 * Live camera preview with a single shutter button (FR-1). Captured photos go
 * to the app cache, are quality-validated (FR-2), and valid ones are handed to
 * [onValidCapture] (Phase 4 extraction). Rejected ones show the retake modal
 * and are deleted immediately (FR-12).
 */
@Composable
fun CaptureScreen(
    onValidCapture: (imagePath: String) -> Unit,
    onCancel: () -> Unit,
    validator: ImageQualityValidator = ImageQualityValidator(),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }
    var failure by remember { mutableStateOf<QualityFailure?>(null) }
    var processing by remember { mutableStateOf(false) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    DisposableEffect(Unit) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener(
            { cameraProvider = future.get() },
            ContextCompat.getMainExecutor(context),
        )
        onDispose { cameraProvider?.unbindAll() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
            },
            update = { previewView ->
                val provider = cameraProvider ?: return@AndroidView
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                try {
                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageCapture,
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "Camera binding failed", e)
                    failure = QualityFailure.CAPTURE_FAILED
                }
            },
        )

        if (processing) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = Color.White,
            )
        }

        // Shutter button.
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 40.dp)
                .size(80.dp)
                .border(4.dp, Color.White, CircleShape)
                .padding(8.dp)
                .background(Color.White, CircleShape)
                .testTag("shutter")
                .clickable(enabled = !processing && cameraProvider != null) {
                    scope.launch {
                        processing = true
                        when (val outcome = captureAndValidate(context, imageCapture, validator)) {
                            is CaptureOutcome.Valid -> onValidCapture(outcome.imagePath)
                            is CaptureOutcome.Invalid -> failure = outcome.failure
                        }
                        processing = false
                    }
                },
        )
    }

    failure?.let { reason ->
        RetakeErrorModal(
            failure = reason,
            onRetake = { failure = null },
            onCancel = {
                failure = null
                onCancel()
            },
        )
    }
}

private sealed interface CaptureOutcome {
    data class Valid(val imagePath: String) : CaptureOutcome
    data class Invalid(val failure: QualityFailure) : CaptureOutcome
}

private suspend fun captureAndValidate(
    context: Context,
    imageCapture: ImageCapture,
    validator: ImageQualityValidator,
): CaptureOutcome {
    val photoFile = withContext(Dispatchers.IO) {
        File.createTempFile("receipt-", ".jpg", context.cacheDir)
    }

    val saved = takePicture(context, imageCapture, photoFile)
    if (!saved) {
        photoFile.delete()
        return CaptureOutcome.Invalid(QualityFailure.CAPTURE_FAILED)
    }

    val result = withContext(Dispatchers.Default) {
        val gray = loadGrayImage(photoFile.absolutePath)
            ?: return@withContext QualityResult.Failed(QualityFailure.CAPTURE_FAILED)
        validator.validate(gray)
    }
    return when (result) {
        is QualityResult.Ok -> CaptureOutcome.Valid(photoFile.absolutePath)
        is QualityResult.Failed -> {
            // Rejected images are discarded right away (FR-12).
            photoFile.delete()
            CaptureOutcome.Invalid(result.failure)
        }
    }
}

private suspend fun takePicture(
    context: Context,
    imageCapture: ImageCapture,
    photoFile: File,
): Boolean = suspendCancellableCoroutine { continuation ->
    val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()
    imageCapture.takePicture(
        outputOptions,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                continuation.resume(true)
            }

            override fun onError(exception: ImageCaptureException) {
                Log.e(TAG, "Image capture failed", exception)
                continuation.resume(false)
            }
        },
    )
}
