package com.expensesnap.app.viewmodel

import com.expensesnap.app.FakeCategoryDao
import com.expensesnap.app.FakeCategoryKeywordDao
import com.expensesnap.app.data.CategoryEntity
import com.expensesnap.app.data.CategoryKeywordEntity
import com.expensesnap.app.logic.CategoryClassifier
import com.expensesnap.app.ocr.ExtractionResult
import com.expensesnap.app.ocr.OcrEngine
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExtractionViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val categoryDao = FakeCategoryDao()
    private val keywordDao = FakeCategoryKeywordDao()
    private val classifier = CategoryClassifier(categoryDao, keywordDao)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private suspend fun seedCategories() {
        categoryDao.insert(CategoryEntity(id = "cat-groceries", name = "Groceries", isDefault = true))
        categoryDao.insert(CategoryEntity(id = "cat-dining", name = "Dining", isDefault = true))
        keywordDao.insert(CategoryKeywordEntity(categoryId = "cat-groceries", keyword = "market"))
    }

    private fun viewModel(
        recognize: (String) -> OcrEngine.OcrOutput,
        timeoutMillis: Long = 8_000L,
    ) = ExtractionViewModel(
        classifier = classifier,
        recognize = recognize,
        ocrDispatcher = testDispatcher,
        timeoutMillis = timeoutMillis,
    )

    private val receiptText = """
        CORNER MARKET
        07/10/2026
        TOTAL ${'$'}12.67
        VISA
    """.trimIndent()

    @Test
    fun readableReceipt_yieldsSuccessWithFields() = runTest(testDispatcher.scheduler) {
        seedCategories()
        val vm = viewModel({ OcrEngine.OcrOutput(receiptText, meanConfidence = 90) })

        val result = vm.extract("/fake/receipt.jpg")

        assertTrue(result is ExtractionResult.Success)
        val fields = (result as ExtractionResult.Success).fields
        assertEquals("CORNER MARKET", fields.vendor)
        assertEquals(12.67, fields.amount!!, 0.001)
        assertEquals("cat-groceries", fields.categoryId)
        assertEquals("Visa", fields.paymentMethod)
    }

    @Test
    fun blankOcrText_yieldsErrorNoDataFound() = runTest(testDispatcher.scheduler) {
        seedCategories()
        val vm = viewModel({ OcrEngine.OcrOutput("  \n ", meanConfidence = 0) })

        assertEquals(ExtractionResult.ErrorNoDataFound, vm.extract("/fake/blank.jpg"))
    }

    @Test
    fun readableTextWithNoExpenseData_yieldsErrorNoDataFound() = runTest(testDispatcher.scheduler) {
        seedCategories()
        val vm = viewModel({ OcrEngine.OcrOutput("hello world nothing here", meanConfidence = 88) })

        assertEquals(ExtractionResult.ErrorNoDataFound, vm.extract("/fake/page.jpg"))
    }

    @Test
    fun lowConfidenceText_yieldsErrorBlurry() = runTest(testDispatcher.scheduler) {
        seedCategories()
        val vm = viewModel({ OcrEngine.OcrOutput("t0t@l garbled 1O.5x", meanConfidence = 15) })

        assertEquals(ExtractionResult.ErrorBlurry, vm.extract("/fake/blurry.jpg"))
    }

    @Test
    fun ocrThrowing_yieldsErrorScanFailed() = runTest(testDispatcher.scheduler) {
        seedCategories()
        val vm = viewModel({ error("native OCR crash") })

        assertEquals(ExtractionResult.ErrorScanFailed, vm.extract("/fake/broken.jpg"))
    }

    @Test
    fun hungOcr_timesOutWithErrorScanFailed() = runTest {
        seedCategories()
        val never = CountDownLatch(1)
        // Real IO dispatcher: the hung call occupies a background thread while
        // runTest's virtual clock advances past the timeout.
        val vm = ExtractionViewModel(
            classifier = classifier,
            recognize = { never.await(); error("unreachable") },
            ocrDispatcher = Dispatchers.IO,
            timeoutMillis = 8_000L,
        )

        assertEquals(ExtractionResult.ErrorScanFailed, vm.extract("/fake/hung.jpg"))
        never.countDown()
    }

    @Test
    fun abandon_deletesPendingImage_andResetsState() = runTest(testDispatcher.scheduler) {
        seedCategories()
        val image = java.io.File.createTempFile("receipt-", ".jpg")
            .apply { writeBytes(byteArrayOf(1)) }
        val vm = viewModel({ OcrEngine.OcrOutput("", meanConfidence = 0) })

        vm.startExtraction(image.absolutePath)
        advanceUntilIdle()
        assertTrue(vm.state.value is ExtractionViewModel.UiState.Done)

        vm.abandon()

        assertTrue(!image.exists())
        assertEquals(ExtractionViewModel.UiState.Idle, vm.state.value)
    }

    @Test
    fun startExtraction_publishesDoneState() = runTest(testDispatcher.scheduler) {
        seedCategories()
        val vm = viewModel({ OcrEngine.OcrOutput(receiptText, meanConfidence = 90) })

        vm.startExtraction("/fake/receipt.jpg")
        advanceUntilIdle()

        val state = vm.state.value
        assertTrue(state is ExtractionViewModel.UiState.Done)
        state as ExtractionViewModel.UiState.Done
        assertEquals("/fake/receipt.jpg", state.imagePath)
        assertTrue(state.result is ExtractionResult.Success)
    }
}
