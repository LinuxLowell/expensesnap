package com.expensesnap.app.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File

/**
 * Wraps Tesseract4Android for fully on-device OCR (FR-6, NFR-1). The bundled
 * `eng.traineddata` (tessdata_fast — LSTM-only, sized for mobile) is copied
 * from APK assets into app-private storage on first use, because Tesseract's
 * native code can only read trained data from a real filesystem path.
 */
class OcrEngine(context: Context) {

    private val appContext = context.applicationContext

    data class OcrOutput(
        val text: String,
        /** Tesseract's mean word confidence, 0–100. */
        val meanConfidence: Int,
    )

    /**
     * Runs OCR on the image at [imagePath] and returns the raw recognized
     * text. Blocking — call from a background dispatcher.
     *
     * The image is decoded with its EXIF orientation applied before OCR:
     * phone cameras store JPEGs in the sensor's native (landscape)
     * orientation and record the upright correction only as an EXIF tag,
     * which Tesseract/Leptonica ignore. Feeding the file directly would give
     * Tesseract sideways text on every portrait capture, which it recognizes
     * as low-confidence garbage and the pipeline misreports as "too blurry".
     *
     * @throws IllegalStateException if Tesseract fails to initialize
     * @throws RuntimeException if the image cannot be read
     */
    fun recognize(imagePath: String): OcrOutput {
        val dataDir = ensureTrainedData()
        val bitmap = loadOrientedBitmap(imagePath)
        val tess = TessBaseAPI()
        try {
            check(tess.init(dataDir.absolutePath, LANGUAGE, TessBaseAPI.OEM_LSTM_ONLY)) {
                "Tesseract initialization failed"
            }
            tess.setImage(bitmap)
            val text = tess.getUTF8Text() ?: ""
            return OcrOutput(text = text, meanConfidence = tess.meanConfidence())
        } finally {
            tess.recycle()
            bitmap.recycle()
        }
    }

    /**
     * Decodes [imagePath] upright: EXIF rotation/flip applied, long edge
     * capped at [MAX_OCR_DIMENSION] to bound native memory on very
     * high-resolution sensors (receipt text is comfortably readable well
     * below the cap).
     */
    private fun loadOrientedBitmap(imagePath: String): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(imagePath, bounds)
        var sampleSize = 1
        val longEdge = maxOf(bounds.outWidth, bounds.outHeight)
        while (longEdge / (sampleSize * 2) >= MAX_OCR_DIMENSION) {
            sampleSize *= 2
        }

        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeFile(imagePath, options)
            ?: throw RuntimeException("Cannot decode image: $imagePath")

        val exif = ExifInterface(imagePath)
        if (exif.rotationDegrees == 0 && !exif.isFlipped) return decoded

        val matrix = Matrix().apply {
            if (exif.isFlipped) postScale(-1f, 1f)
            postRotate(exif.rotationDegrees.toFloat())
        }
        val oriented = Bitmap.createBitmap(
            decoded, 0, 0, decoded.width, decoded.height, matrix, true,
        )
        if (oriented !== decoded) decoded.recycle()
        return oriented
    }

    /**
     * Ensures `<filesDir>/tesseract/tessdata/eng.traineddata` exists and
     * matches the bundled asset, copying it out of the APK if needed. Returns
     * the Tesseract data directory (the parent of `tessdata/`).
     */
    private fun ensureTrainedData(): File {
        val dataDir = File(appContext.filesDir, "tesseract")
        val trainedData = File(dataDir, "tessdata/$LANGUAGE.traineddata")
        val assetPath = "tessdata/$LANGUAGE.traineddata"
        val assetSize = appContext.assets.openFd(assetPath).use { it.length }
        if (!trainedData.exists() || trainedData.length() != assetSize) {
            trainedData.parentFile?.mkdirs()
            appContext.assets.open(assetPath).use { input ->
                trainedData.outputStream().use { output -> input.copyTo(output) }
            }
        }
        return dataDir
    }

    private companion object {
        const val LANGUAGE = "eng"

        /** Long-edge cap for the decoded OCR bitmap. */
        const val MAX_OCR_DIMENSION = 4096
    }
}
