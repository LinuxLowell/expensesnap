package com.expensesnap.app.ui

import android.Manifest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.expensesnap.app.logic.ImageQualityValidator
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end capture tests using the emulator camera: a real photo is taken,
 * saved, decoded, and validated. The blur threshold is steered per-test to
 * force each verdict deterministically (real-device threshold tuning happens
 * in Phase 11).
 */
@RunWith(AndroidJUnit4::class)
class CaptureScreenTest {

    @get:Rule
    val cameraPermission: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.CAMERA)

    @get:Rule
    val compose = createComposeRule()

    private fun waitForShutterAndClick() {
        compose.waitUntil(timeoutMillis = 30_000) {
            compose.onAllNodes(hasTestTag("shutter") and isEnabled())
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("shutter").performClick()
    }

    @Test
    fun captureFailingValidation_showsRetakeModal() {
        // Impossible sharpness bar: any real photo registers as blurry (FR-2).
        val strictValidator = ImageQualityValidator(blurVarianceThreshold = Double.MAX_VALUE)

        compose.setContent {
            CaptureScreen(
                onValidCapture = { error("must not be called for a rejected photo") },
                onCancel = {},
                validator = strictValidator,
            )
        }

        waitForShutterAndClick()

        compose.waitUntil(timeoutMillis = 30_000) {
            compose.onAllNodes(hasTestTag("shutter")).fetchSemanticsNodes().isEmpty() ||
                runCatching {
                    compose.onNodeWithText("Photo is too blurry").assertIsDisplayed()
                }.isSuccess
        }
        compose.onNodeWithText("Photo is too blurry").assertIsDisplayed()
        compose.onNodeWithText("Retake").assertIsDisplayed()
        compose.onNodeWithText("Cancel").assertIsDisplayed()
    }

    @Test
    fun capturePassingValidation_handsImagePathForward() {
        // Accept-anything thresholds: the handoff must receive a real file.
        val lenientValidator = ImageQualityValidator(
            blurVarianceThreshold = 0.0,
            darkLuminanceThreshold = -1.0,
            brightLuminanceThreshold = 256.0,
            minPaperFraction = 0.0,
        )

        var capturedPath: String? = null
        compose.setContent {
            CaptureScreen(
                onValidCapture = { capturedPath = it },
                onCancel = {},
                validator = lenientValidator,
            )
        }

        waitForShutterAndClick()

        compose.waitUntil(timeoutMillis = 30_000) { capturedPath != null }
        val file = File(capturedPath!!)
        assertTrue("captured image should exist at handoff", file.exists())
        assertTrue("captured image should not be empty", file.length() > 0)
        file.delete()
    }
}
