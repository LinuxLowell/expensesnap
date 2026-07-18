package com.expensesnap.app.logic

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageQualityValidatorTest {

    private val validator = ImageQualityValidator()
    private val size = 128

    /** Sharp, well-lit "receipt": white paper with dark text-like rows. */
    private fun sharpReceiptImage(): GrayImage {
        val p = IntArray(size * size)
        val random = Random(42)
        for (y in 0 until size) {
            for (x in 0 until size) {
                // Every 6th row is a dark "text line" with jittered edges.
                val isTextRow = y % 6 == 0
                p[y * size + x] = when {
                    isTextRow && x % 3 != 0 -> random.nextInt(0, 40)
                    else -> random.nextInt(200, 236)
                }
            }
        }
        return GrayImage(p, size, size)
    }

    /** Smooth mid-gray gradient: reasonable exposure but no sharp edges. */
    private fun blurryImage(): GrayImage {
        val p = IntArray(size * size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                p[y * size + x] = 100 + ((x + y) * 55) / (2 * size - 2)
            }
        }
        return GrayImage(p, size, size)
    }

    private fun uniformImage(luminance: Int): GrayImage =
        GrayImage(IntArray(size * size) { luminance }, size, size)

    @Test
    fun sharpWellLitImage_passes() {
        assertEquals(QualityResult.Ok, validator.validate(sharpReceiptImage()))
    }

    @Test
    fun blurryImage_failsAsBlurry() {
        assertEquals(
            QualityResult.Failed(QualityFailure.BLURRY),
            validator.validate(blurryImage()),
        )
    }

    @Test
    fun darkImage_failsAsTooDark() {
        assertEquals(
            QualityResult.Failed(QualityFailure.TOO_DARK),
            validator.validate(uniformImage(15)),
        )
    }

    @Test
    fun overexposedImage_failsAsOverexposed() {
        assertEquals(
            QualityResult.Failed(QualityFailure.OVEREXPOSED),
            validator.validate(uniformImage(245)),
        )
    }

    @Test
    fun imageWithAlmostNoPaperArea_failsAsPoorlyCropped() {
        // Mostly mid-dark scene (mean ~90): exposure OK but no receipt in frame.
        val p = IntArray(size * size) { 90 }
        // A sliver of paper: 5% of pixels bright.
        for (i in 0 until (size * size) / 20) p[i] = 250
        assertEquals(
            QualityResult.Failed(QualityFailure.POORLY_CROPPED),
            validator.validate(GrayImage(p, size, size)),
        )
    }

    @Test
    fun laplacianVariance_isHigherForSharpThanBlurryImages() {
        val sharp = validator.laplacianVariance(sharpReceiptImage())
        val blurry = validator.laplacianVariance(blurryImage())
        assertTrue(
            "expected sharp variance ($sharp) >> blurry variance ($blurry)",
            sharp > blurry * 100,
        )
    }
}
