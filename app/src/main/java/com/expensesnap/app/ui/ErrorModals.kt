package com.expensesnap.app.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.expensesnap.app.ocr.ExtractionResult

/**
 * Distinct modals for each extraction error state (FR-8), each offering the
 * two fallback paths: retake the photo or switch to manual entry.
 *
 * The email-share flow (FR-4) reuses these modals with a share-appropriate
 * [retakeLabel] (there is no photo to retake) and a [message] override.
 */
@Composable
fun ExtractionErrorModal(
    error: ExtractionResult,
    onRetake: () -> Unit,
    onManualEntry: () -> Unit,
    retakeLabel: String = "Retake",
    message: String? = null,
) {
    val (tag, title, defaultMessage) = when (error) {
        ExtractionResult.ErrorNoDataFound -> Triple(
            "error-no-data",
            "No expense data found",
            "We couldn't find an amount or date on this receipt. " +
                "Try a closer, straighter shot — or enter the expense yourself.",
        )
        ExtractionResult.ErrorScanFailed -> Triple(
            "error-scan-failed",
            "Scan failed",
            "Something went wrong while reading the receipt. " +
                "You can retake the photo or enter the expense yourself.",
        )
        ExtractionResult.ErrorBlurry -> Triple(
            "error-blurry",
            "Photo is too blurry",
            "The text is too blurry to read. Hold the phone steady and make " +
                "sure the receipt is well lit, or enter the expense yourself.",
        )
        is ExtractionResult.Success -> return
    }

    AlertDialog(
        modifier = Modifier.testTag(tag),
        onDismissRequest = onManualEntry,
        title = { Text(title) },
        text = { Text(message ?: defaultMessage) },
        confirmButton = {
            TextButton(onClick = onRetake) { Text(retakeLabel) }
        },
        dismissButton = {
            TextButton(onClick = onManualEntry) { Text("Enter Manually") }
        },
    )
}
