package com.expensesnap.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.expensesnap.app.ocr.ExtractionResult
import com.expensesnap.app.ui.AboutScreen
import com.expensesnap.app.ui.CaptureScreen
import com.expensesnap.app.ui.CategoryManagementScreen
import com.expensesnap.app.ui.DashboardScreen
import com.expensesnap.app.ui.ExpenseEditScreen
import com.expensesnap.app.ui.ExpenseListScreen
import com.expensesnap.app.ui.ExtractionErrorModal
import com.expensesnap.app.ui.HomeScreen
import com.expensesnap.app.ui.ManualEntryScreen
import com.expensesnap.app.ui.ReportsScreen
import com.expensesnap.app.ui.ReviewConfirmScreen
import com.expensesnap.app.ui.SettingsScreen
import com.expensesnap.app.ui.rememberCameraGuardedAction
import com.expensesnap.app.viewmodel.DashboardViewModel.Period
import com.expensesnap.app.viewmodel.ExtractionViewModel
import kotlinx.coroutines.launch

object Routes {
    const val HOME = "home"
    const val CAPTURE = "capture"
    const val MANUAL_ENTRY = "manual-entry"
    const val REVIEW = "review"
    const val CATEGORIES = "categories"
    const val DASHBOARD = "dashboard"
    const val REPORTS = "reports"
    const val ABOUT = "about"
    const val SETTINGS = "settings"

    /** Route patterns with arguments (FR-17/FR-18). */
    const val EXPENSES = "expenses?period={period}"
    const val EXPENSE_EDIT = "expenses/{expenseId}/edit"

    /** Concrete expense-list route scoped to [period]. */
    fun expenses(period: Period): String = "expenses?period=${period.name}"

    /** Concrete edit route for one expense. */
    fun expenseEdit(expenseId: String): String = "expenses/$expenseId/edit"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val startDestination = intent.getStringExtra(EXTRA_START_DESTINATION)
        setContent {
            ExpenseSnapApp(startDestination)
        }
    }

    companion object {
        /**
         * Optional route to open on launch; used by the share flow's
         * "Enter Manually" fallback to land directly on manual entry.
         */
        const val EXTRA_START_DESTINATION = "com.expensesnap.app.extra.START_DESTINATION"
    }
}

@Composable
fun ExpenseSnapApp(startDestination: String? = null) {
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            val navController = rememberNavController()
            // Activity-scoped: capture starts extraction here and the review
            // route reads the result from the same instance.
            val extractionViewModel: ExtractionViewModel =
                viewModel(factory = ExtractionViewModel.Factory)
            val snackbarHostState = remember { SnackbarHostState() }
            val scope = rememberCoroutineScope()

            fun popToHome() {
                navController.popBackStack(Routes.HOME, inclusive = false)
            }

            // Only manual entry is a valid external entry point; anything
            // else stays on HOME.
            LaunchedEffect(Unit) {
                if (startDestination == Routes.MANUAL_ENTRY) {
                    navController.navigate(Routes.MANUAL_ENTRY)
                }
            }

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                snackbarHost = { SnackbarHost(snackbarHostState) },
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = Routes.HOME,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    composable(Routes.HOME) {
                        HomeScreen(
                            onCaptureReceipt = { navController.navigate(Routes.CAPTURE) },
                            onAddManually = { navController.navigate(Routes.MANUAL_ENTRY) },
                            onViewDashboard = { navController.navigate(Routes.DASHBOARD) },
                            onManageCategories = { navController.navigate(Routes.CATEGORIES) },
                            onSettings = { navController.navigate(Routes.SETTINGS) },
                            onAbout = { navController.navigate(Routes.ABOUT) },
                        )
                    }
                    composable(Routes.ABOUT) {
                        AboutScreen(onBack = { popToHome() })
                    }
                    composable(Routes.SETTINGS) {
                        SettingsScreen(onBack = { popToHome() })
                    }
                    composable(Routes.CAPTURE) {
                        CaptureScreen(
                            onValidCapture = { imagePath ->
                                extractionViewModel.startExtraction(imagePath)
                                navController.navigate(Routes.REVIEW) {
                                    popUpTo(Routes.HOME)
                                }
                            },
                            onCancel = { popToHome() },
                        )
                    }
                    composable(Routes.MANUAL_ENTRY) {
                        ManualEntryScreen(
                            onSaved = { conversionNotice ->
                                conversionNotice?.let {
                                    scope.launch { snackbarHostState.showSnackbar(it) }
                                }
                                popToHome()
                            },
                            onCancel = { popToHome() },
                        )
                    }
                    composable(Routes.CATEGORIES) {
                        CategoryManagementScreen(onBack = { popToHome() })
                    }
                    composable(Routes.DASHBOARD) {
                        // The empty-state CTA needs the same camera-permission
                        // guard as the home capture button (FR-1).
                        val captureAction = rememberCameraGuardedAction(
                            onGranted = {
                                navController.navigate(Routes.CAPTURE) {
                                    popUpTo(Routes.HOME)
                                }
                            },
                            onDenied = {
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        "Camera permission is required to capture receipts."
                                    )
                                }
                            },
                        )
                        DashboardScreen(
                            onCaptureReceipt = captureAction,
                            onViewAllExpenses = { period ->
                                navController.navigate(Routes.expenses(period))
                            },
                            onViewReports = { navController.navigate(Routes.REPORTS) },
                            onBack = { popToHome() },
                        )
                    }
                    composable(Routes.REPORTS) {
                        ReportsScreen(onBack = { navController.popBackStack() })
                    }
                    composable(
                        route = Routes.EXPENSES,
                        arguments = listOf(
                            navArgument("period") {
                                type = NavType.StringType
                                defaultValue = Period.WEEK.name
                            }
                        ),
                    ) { entry ->
                        val period = entry.arguments?.getString("period")
                            ?.let { runCatching { Period.valueOf(it) }.getOrNull() }
                            ?: Period.WEEK
                        ExpenseListScreen(
                            initialPeriod = period,
                            onEditExpense = { expenseId ->
                                navController.navigate(Routes.expenseEdit(expenseId))
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(
                        route = Routes.EXPENSE_EDIT,
                        arguments = listOf(
                            navArgument("expenseId") { type = NavType.StringType }
                        ),
                    ) { entry ->
                        ExpenseEditScreen(
                            expenseId = requireNotNull(entry.arguments?.getString("expenseId")),
                            onSaved = { conversionNotice ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        conversionNotice ?: "Expense updated"
                                    )
                                }
                                navController.popBackStack()
                            },
                            onCancel = { navController.popBackStack() },
                        )
                    }
                    composable(Routes.REVIEW) {
                        ExtractionFlow(
                            extractionViewModel = extractionViewModel,
                            navController = navController,
                            onSaved = { conversionNotice ->
                                extractionViewModel.reset()
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        conversionNotice ?: "Expense saved"
                                    )
                                }
                                popToHome()
                            },
                            onCancel = {
                                // ReviewViewModel.discard() already deleted the image.
                                extractionViewModel.reset()
                                popToHome()
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Renders the extraction flow: progress, then review on success or a distinct error modal. */
@Composable
private fun ExtractionFlow(
    extractionViewModel: ExtractionViewModel,
    navController: NavHostController,
    onSaved: (conversionNotice: String?) -> Unit,
    onCancel: () -> Unit,
) {
    val state by extractionViewModel.state.collectAsState()
    when (val current = state) {
        ExtractionViewModel.UiState.Idle -> Unit

        ExtractionViewModel.UiState.InProgress -> Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CircularProgressIndicator()
            Text("Reading receipt…", style = MaterialTheme.typography.bodyLarge)
        }

        is ExtractionViewModel.UiState.Done -> when (val result = current.result) {
            is ExtractionResult.Success -> ReviewConfirmScreen(
                fields = result.fields,
                imagePath = current.imagePath,
                onSaved = onSaved,
                onCancel = onCancel,
            )
            else -> ExtractionErrorModal(
                error = result,
                onRetake = {
                    extractionViewModel.abandon()
                    navController.navigate(Routes.CAPTURE) { popUpTo(Routes.HOME) }
                },
                onManualEntry = {
                    extractionViewModel.abandon()
                    navController.navigate(Routes.MANUAL_ENTRY) { popUpTo(Routes.HOME) }
                },
            )
        }
    }
}
