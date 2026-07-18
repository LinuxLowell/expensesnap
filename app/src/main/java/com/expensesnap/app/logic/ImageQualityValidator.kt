package com.expensesnap.app.logic

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlin.math.roundToInt

/** Why a captured image was rejected (FR-2, FR-8 error states). */
enum class QualityFailure {
    /** The camera could not take or save the picture at all. */
    CAPTURE_FAILED,

    /** Laplacian variance below threshold — image is out of focus or shaken. */
    BLURRY,

    /** Average luminance too low — poorly lit. */
    TOO_DARK,

    /** Average luminance too high — washed out / glare. */
    OVEREXPOSED,

    /** Too little bright "paper" area in frame — receipt likely cut off or too far away. */
    POORLY_CROPPED,
}

sealed interface QualityResult {
    data object Ok : QualityResult
    data class Failed(val failure: QualityFailure) : QualityResult
}

/** A grayscale image as a flat row-major luminance array (0–255 per pixel). */
class GrayImage(val pixels: IntArray, val width: Int, val height: Int) {
    init {
        require(pixels.size == width * height) { "pixel buffer does not match dimensions" }
    }
}

/**
 * Post-capture receipt photo validation (FR-2): blur via Laplacian variance,
 * exposure via average luminance, and a crop heuristic via the fraction of
 * bright (paper-like) pixels in frame.
 *
 * Thresholds are defaults chosen for downscaled (~512 px) images and will be
 * tuned on real devices in Phase 11 — Laplacian variance in particular varies
 * by camera sensor.
 */
class ImageQualityValidator(
    private val blurVarianceThreshold: Double = 60.0,
    private val darkLuminanceThreshold: Double = 40.0,
    private val brightLuminanceThreshold: Double = 215.0,
    private val paperPixelLuminance: Int = 140,
    private val minPaperFraction: Double = 0.15,
) {

    fun validate(image: GrayImage): QualityResult {
        val meanLuminance = image.pixels.average()
        if (meanLuminance < darkLuminanceThreshold) {
            return QualityResult.Failed(QualityFailure.TOO_DARK)
        }
        if (meanLuminance > brightLuminanceThreshold) {
            return QualityResult.Failed(QualityFailure.OVEREXPOSED)
        }

        val paperFraction =
            image.pixels.count { it >= paperPixelLuminance }.toDouble() / image.pixels.size
        if (paperFraction < minPaperFraction) {
            return QualityResult.Failed(QualityFailure.POORLY_CROPPED)
        }

        if (laplacianVariance(image) < blurVarianceThreshold) {
            return QualityResult.Failed(QualityFailure.BLURRY)
        }

        return QualityResult.Ok
    }

    /**
     * Variance of the 4-neighbour Laplacian over interior pixels. Sharp edges
     * produce large positive/negative responses, so low variance means blur.
     */
    internal fun laplacianVariance(image: GrayImage): Double {
        val (p, w, h) = Triple(image.pixels, image.width, image.height)
        if (w < 3 || h < 3) return 0.0
        val responses = DoubleArray((w - 2) * (h - 2))
        var i = 0
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val c = p[y * w + x]
                responses[i++] = (p[(y - 1) * w + x] + p[(y + 1) * w + x] +
                    p[y * w + x - 1] + p[y * w + x + 1] - 4.0 * c)
            }
        }
        val mean = responses.average()
        return responses.sumOf { (it - mean) * (it - mean) } / responses.size
    }

    companion object {
        /** Long edge the image is downscaled to before analysis. */
        const val ANALYSIS_MAX_DIMENSION = 512
    }
}

/** Decodes [path], downscales it, and converts to grayscale for validation. */
fun loadGrayImage(path: String): GrayImage? {
    val source = BitmapFactory.decodeFile(path) ?: return null
    val scale = ImageQualityValidator.ANALYSIS_MAX_DIMENSION.toDouble() /
        maxOf(source.width, source.height)
    val bitmap = if (scale < 1.0) {
        Bitmap.createScaledBitmap(
            source,
            (source.width * scale).roundToInt().coerceAtLeast(1),
            (source.height * scale).roundToInt().coerceAtLeast(1),
            true,
        )
    } else {
        source
    }

    val w = bitmap.width
    val h = bitmap.height
    val argb = IntArray(w * h)
    bitmap.getPixels(argb, 0, w, 0, 0, w, h)
    val gray = IntArray(w * h)
    for (i in argb.indices) {
        val c = argb[i]
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        // ITU-R BT.601 luma weights.
        gray[i] = (0.299 * r + 0.587 * g + 0.114 * b).roundToInt().coerceIn(0, 255)
    }
    return GrayImage(gray, w, h)
}
