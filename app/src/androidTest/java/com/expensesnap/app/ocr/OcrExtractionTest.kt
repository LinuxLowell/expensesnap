package com.expensesnap.app.ocr

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import androidx.exifinterface.media.ExifInterface
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.expensesnap.app.data.AppDatabase
import com.expensesnap.app.data.DatabaseSeeder
import com.expensesnap.app.logic.CategoryClassifier
import com.expensesnap.app.viewmodel.ExtractionViewModel
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end extraction tests running real Tesseract OCR on-device against
 * synthetic receipt images rendered with Canvas. Uses [kotlinx.coroutines.runBlocking]
 * (not runTest) so the 8s extraction timeout runs on the real clock while
 * native OCR grinds.
 */
@RunWith(AndroidJUnit4::class)
class OcrExtractionTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var viewModel: ExtractionViewModel
    private val tempFiles = mutableListOf<File>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        runBlocking {
            DatabaseSeeder(database.categoryDao(), database.categoryKeywordDao()).seedIfNeeded()
        }
        val engine = OcrEngine(context)
        viewModel = ExtractionViewModel(
            classifier = CategoryClassifier(
                database.categoryDao(),
                database.categoryKeywordDao(),
            ),
            recognize = engine::recognize,
        )
    }

    @After
    fun tearDown() {
        database.close()
        tempFiles.forEach { it.delete() }
    }

    /** Renders [lines] as large black text on a white receipt-shaped bitmap. */
    private fun renderReceipt(lines: List<String>): String {
        val bitmap = Bitmap.createBitmap(1200, 1600, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 56f
            typeface = Typeface.MONOSPACE
        }
        lines.forEachIndexed { index, line ->
            canvas.drawText(line, 80f, 200f + index * 100f, paint)
        }
        val file = File.createTempFile("test-receipt-", ".jpg", context.cacheDir)
        tempFiles += file
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        bitmap.recycle()
        return file.absolutePath
    }

    @Test
    fun clearReceipt_producesSuccessWithAllFields_withinTimeBudget() = runBlocking {
        // "WHOLE FOODS" hits a seeded Groceries keyword, exercising the
        // real classifier over the real keyword table.
        val path = renderReceipt(
            listOf(
                "WHOLE FOODS MARKET",
                "07/10/2026",
                "MILK        3.49",
                "BREAD       2.99",
                "TOTAL     $12.67",
                "PAID VISA",
            )
        )

        val startedAt = System.currentTimeMillis()
        val result = viewModel.extract(path)
        val elapsedMillis = System.currentTimeMillis() - startedAt

        assertTrue("expected Success, got $result", result is ExtractionResult.Success)
        val fields = (result as ExtractionResult.Success).fields
        val groceries = database.categoryDao().getAll().first().first { it.name == "Groceries" }

        assertEquals("WHOLE FOODS MARKET", fields.vendor)
        assertEquals(1783641600000L, fields.dateMillis) // 2026-07-10T00:00Z
        assertEquals(12.67, fields.amount!!, 0.001)
        assertEquals(groceries.id, fields.categoryId)
        assertEquals("Visa", fields.paymentMethod)
        // NFR-4: near real-time — must land within the pipeline's own budget.
        assertTrue("extraction took ${elapsedMillis}ms", elapsedMillis < 8_000)
    }

    /**
     * Saves a copy of [path] the way phone cameras save portrait captures:
     * pixels rotated 90° counter-clockwise (sensor orientation) plus an EXIF
     * ORIENTATION_ROTATE_90 tag telling consumers how to display it upright.
     */
    private fun exifRotatedCopy(path: String): String {
        val upright = BitmapFactory.decodeFile(path)!!
        val matrix = Matrix().apply { postRotate(-90f) }
        val sideways = Bitmap.createBitmap(
            upright, 0, 0, upright.width, upright.height, matrix, true,
        )
        upright.recycle()
        val file = File.createTempFile("test-receipt-exif-", ".jpg", context.cacheDir)
        tempFiles += file
        file.outputStream().use { sideways.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        sideways.recycle()
        ExifInterface(file.absolutePath).apply {
            setAttribute(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_ROTATE_90.toString(),
            )
            saveAttributes()
        }
        return file.absolutePath
    }

    /**
     * Regression: Leptonica ignores the EXIF orientation tag, so before
     * OcrEngine applied it itself, every real-device portrait capture reached
     * Tesseract sideways and surfaced as ErrorBlurry regardless of sharpness.
     */
    @Test
    fun exifRotatedReceipt_extractsSameFieldsAsUpright() = runBlocking {
        val path = exifRotatedCopy(
            renderReceipt(
                listOf(
                    "CORNER MARKET",
                    "07/10/2026",
                    "MILK        3.49",
                    "BREAD       2.99",
                    "TOTAL     $12.67",
                    "PAID VISA",
                )
            )
        )

        val result = viewModel.extract(path)

        assertTrue("expected Success, got $result", result is ExtractionResult.Success)
        val fields = (result as ExtractionResult.Success).fields
        assertEquals("CORNER MARKET", fields.vendor)
        assertEquals(12.67, fields.amount!!, 0.001)
    }

    @Test
    fun imageWithNoText_producesErrorNoDataFound() = runBlocking {
        val path = renderReceipt(emptyList()) // plain white image

        val result = viewModel.extract(path)

        assertEquals(ExtractionResult.ErrorNoDataFound, result)
    }

    @Test
    fun unreadableImagePath_producesErrorScanFailed() = runBlocking {
        val result = viewModel.extract("/nonexistent/receipt.jpg")

        assertEquals(ExtractionResult.ErrorScanFailed, result)
    }

    @Test
    fun appCannotObserveConnectivity() {
        // NFR-1 guard, revised for FR-21: the app now holds INTERNET for the
        // opt-in exchange-rate lookups, but extraction still cannot phone
        // home selectively — the app must not even be able to observe
        // connectivity state. (Network behavior gating is covered by
        // PrivacyAuditTest and the CurrencyConverter unit tests.)
        assertEquals(
            PackageManager.PERMISSION_DENIED,
            context.packageManager.checkPermission(
                android.Manifest.permission.ACCESS_NETWORK_STATE,
                context.packageName,
            ),
        )
    }
}
