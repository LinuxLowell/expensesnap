package com.expensesnap.app.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.expensesnap.app.logic.QualityFailure

/**
 * Error modal shown when a capture fails validation (FR-2/FR-8), with a
 * distinct message per failure state and Retake/Cancel actions.
 */
@Composable
fun RetakeErrorModal(
    failure: QualityFailure,
    onRetake: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(failure.title()) },
        text = { Text(failure.message()) },
        confirmButton = {
            TextButton(onClick = onRetake) { Text("Retake") }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Cancel") }
        },
    )
}

private fun QualityFailure.title(): String = when (this) {
    QualityFailure.CAPTURE_FAILED -> "Couldn't take picture"
    QualityFailure.BLURRY -> "Photo is too blurry"
    QualityFailure.TOO_DARK -> "Photo is too dark"
    QualityFailure.OVEREXPOSED -> "Photo is overexposed"
    QualityFailure.POORLY_CROPPED -> "Receipt not in frame"
}

private fun QualityFailure.message(): String = when (this) {
    QualityFailure.CAPTURE_FAILED ->
        "Something went wrong while taking the picture. Please try again."
    QualityFailure.BLURRY ->
        "The receipt text won't be readable. Hold the phone steady and try again."
    QualityFailure.TOO_DARK ->
        "There isn't enough light to read the receipt. Move somewhere brighter and try again."
    QualityFailure.OVEREXPOSED ->
        "The photo is washed out. Avoid direct light or glare and try again."
    QualityFailure.POORLY_CROPPED ->
        "The receipt should fill most of the frame. Move closer and try again."
}
