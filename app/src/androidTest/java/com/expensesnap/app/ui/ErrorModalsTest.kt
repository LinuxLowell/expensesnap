package com.expensesnap.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.expensesnap.app.ocr.ExtractionResult
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ErrorModalsTest {

    @get:Rule
    val compose = createComposeRule()

    private fun setModal(error: ExtractionResult): Pair<() -> Boolean, () -> Boolean> {
        var retake = false
        var manual = false
        compose.setContent {
            ExtractionErrorModal(
                error = error,
                onRetake = { retake = true },
                onManualEntry = { manual = true },
            )
        }
        return Pair({ retake }, { manual })
    }

    @Test
    fun noDataFound_showsDistinctModal_withWorkingActions() {
        val (retake, _) = setModal(ExtractionResult.ErrorNoDataFound)

        compose.onNodeWithTag("error-no-data").assertIsDisplayed()
        compose.onNodeWithText("No expense data found").assertIsDisplayed()
        compose.onNodeWithText("Enter Manually").assertIsDisplayed()
        compose.onNodeWithText("Retake").performClick()
        assertTrue(retake())
    }

    @Test
    fun scanFailed_showsDistinctModal_withWorkingActions() {
        val (_, manual) = setModal(ExtractionResult.ErrorScanFailed)

        compose.onNodeWithTag("error-scan-failed").assertIsDisplayed()
        compose.onNodeWithText("Scan failed").assertIsDisplayed()
        compose.onNodeWithText("Retake").assertIsDisplayed()
        compose.onNodeWithText("Enter Manually").performClick()
        assertTrue(manual())
    }

    @Test
    fun blurry_showsDistinctModal_withWorkingActions() {
        val (retake, manual) = setModal(ExtractionResult.ErrorBlurry)

        compose.onNodeWithTag("error-blurry").assertIsDisplayed()
        compose.onNodeWithText("Photo is too blurry").assertIsDisplayed()
        compose.onNodeWithText("Enter Manually").performClick()
        assertTrue(manual())
        assertTrue(!retake())
    }
}
