package com.expensesnap.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.expensesnap.app.data.AppDatabase
import com.expensesnap.app.data.DatabaseSeeder
import com.expensesnap.app.data.ExpenseEntity
import com.expensesnap.app.data.ExpenseSource
import com.expensesnap.app.viewmodel.DashboardViewModel
import com.expensesnap.app.viewmodel.DashboardViewModel.Period
import java.text.NumberFormat
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Dashboard (FR-13/FR-14) against a real Room database and the real clock.
 * Expected totals are computed per period from the same inserted expenses,
 * so the assertions hold on any calendar date the test runs.
 */
@RunWith(AndroidJUnit4::class)
class DashboardScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var database: AppDatabase
    private lateinit var viewModel: DashboardViewModel

    private val currency = NumberFormat.getCurrencyInstance(Locale.US)
    private val today: LocalDate = LocalDate.now()

    private val inserted = mutableListOf<ExpenseEntity>()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        runBlocking {
            DatabaseSeeder(database.categoryDao(), database.categoryKeywordDao()).seedIfNeeded()
        }
        viewModel = DashboardViewModel(database.expenseDao(), database.categoryDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun utcMillis(date: LocalDate): Long =
        date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun insertExpense(date: LocalDate, amount: Double, categoryName: String?) {
        val categoryId = categoryName?.let { name ->
            runBlocking { database.categoryDao().getAll().first() }.first { it.name == name }.id
        }
        val expense = ExpenseEntity(
            vendor = "Vendor",
            date = utcMillis(date),
            amount = amount,
            categoryId = categoryId,
            paymentMethod = null,
            source = ExpenseSource.MANUAL,
        )
        runBlocking { database.expenseDao().insert(expense) }
        inserted += expense
    }

    private fun expectedTotal(period: Period): Double {
        val (from, to) = DashboardViewModel.periodRange(period, today)
        return inserted.filter { it.date in from..to }.sumOf { it.amount }
    }

    private fun seedExpenses() {
        insertExpense(today, 30.00, "Groceries")
        insertExpense(today, 12.50, null)
        // First day of the current year: in the year view, and possibly in
        // narrower views when the test runs in early January — expectedTotal
        // accounts for that.
        insertExpense(today.withDayOfYear(1), 100.00, "Travel")
    }

    private fun setDashboardContent() {
        compose.setContent {
            DashboardScreen(
                onCaptureReceipt = {},
                onViewAllExpenses = {},
                onViewReports = {},
                onBack = {},
                viewModel = viewModel,
            )
        }
    }

    /** FR-13: week view loads by default with the total and the category chart. */
    @Test
    fun dashboardOpens_onCurrentWeek_withTotalAndPieChart() {
        seedExpenses()
        setDashboardContent()

        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithTag("dashboard-total").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("period-Week").assertIsSelected()
        compose.onNodeWithTag("dashboard-total")
            .assertTextEquals(currency.format(expectedTotal(Period.WEEK)))
        compose.onNodeWithTag("category-pie-chart").assertIsDisplayed()
    }

    /** FR-14 + chart AC: toggling recalculates, and the chart segments match the state. */
    @Test
    fun switchingToYear_recalculatesTotal_andChartMatchesViewModelSlices() {
        seedExpenses()
        setDashboardContent()

        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithTag("dashboard-total").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("period-Year").performClick()

        compose.waitUntil(timeoutMillis = 10_000) {
            viewModel.state.value.let { it.loaded && it.period == Period.YEAR }
        }
        compose.onNodeWithTag("dashboard-total")
            .assertTextEquals(currency.format(expectedTotal(Period.YEAR)))

        // The chart's content description is generated from the same slices
        // the ViewModel emitted — segments and state cannot disagree.
        val slices = viewModel.state.value.slices
        assertTrue(slices.any { it.name == "Travel" })
        compose.onNodeWithContentDescription(sliceSummary(slices)).assertIsDisplayed()
    }

    /** Empty-period AC: no data shows the empty state, not a blank chart. */
    @Test
    fun periodWithNoExpenses_showsEmptyStateWithCaptureCta() {
        setDashboardContent()

        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithTag("empty-state").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("No expenses yet — capture your first receipt").assertIsDisplayed()
        compose.onNodeWithText("Capture Receipt").assertIsDisplayed()
        assertTrue(compose.onAllNodesWithTag("category-pie-chart").fetchSemanticsNodes().isEmpty())
    }

    /** The empty-state CTA hands off to the capture flow. */
    @Test
    fun emptyStateCta_invokesCaptureCallback() {
        var captureRequested = false
        compose.setContent {
            DashboardScreen(
                onCaptureReceipt = { captureRequested = true },
                onViewAllExpenses = {},
                onViewReports = {},
                onBack = {},
                viewModel = viewModel,
            )
        }

        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithTag("empty-state").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Capture Receipt").performClick()

        assertTrue(captureRequested)
    }

    /** FR-17 entry point: "View All Expenses" hands over the period on screen. */
    @Test
    fun viewAllExpenses_passesCurrentlySelectedPeriod() {
        seedExpenses()
        var requestedPeriod: Period? = null
        compose.setContent {
            DashboardScreen(
                onCaptureReceipt = {},
                onViewAllExpenses = { requestedPeriod = it },
                onViewReports = {},
                onBack = {},
                viewModel = viewModel,
            )
        }

        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithTag("dashboard-total").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("period-Month").performClick()
        compose.waitUntil(timeoutMillis = 10_000) {
            viewModel.state.value.period == Period.MONTH
        }
        compose.onNodeWithTag("view-all-expenses").performScrollTo().performClick()

        assertEquals(Period.MONTH, requestedPeriod)
    }
}
