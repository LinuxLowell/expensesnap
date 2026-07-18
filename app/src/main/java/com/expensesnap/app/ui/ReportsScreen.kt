package com.expensesnap.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.expensesnap.app.viewmodel.DashboardViewModel.Period
import com.expensesnap.app.viewmodel.ReportsViewModel
import java.text.NumberFormat
import java.util.Locale

private val CURRENCY = NumberFormat.getCurrencyInstance(Locale.US)

// Reports offer only these two periods (FR-16); Week stays dashboard-only.
private val REPORT_PERIODS = listOf(Period.MONTH, Period.YEAR)

/**
 * Monthly/annual reports (FR-16): total spend for the selected period with
 * two independent breakdowns — by category and by vendor.
 */
@Composable
fun ReportsScreen(
    onBack: () -> Unit,
    viewModel: ReportsViewModel = viewModel(factory = ReportsViewModel.Factory),
) {
    val state by viewModel.state.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
    ) {
        Text("Reports", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))

        PeriodSelector(
            selected = state.period,
            onSelect = viewModel::onPeriodChange,
            periods = REPORT_PERIODS,
        )
        Spacer(Modifier.height(24.dp))

        when {
            !state.loaded -> Unit // first database emission is imminent

            state.byVendor.isEmpty() -> Text(
                text = "No expenses in this period.",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(vertical = 48.dp)
                    .testTag("reports-empty"),
            )

            else -> Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = CURRENCY.format(state.total),
                        style = MaterialTheme.typography.displaySmall,
                        modifier = Modifier.testTag("report-total"),
                    )
                    Text(
                        text = "Total spent · ${state.period.summaryLabel}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(24.dp))

                Text("By Category", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Column(modifier = Modifier.fillMaxWidth()) {
                    state.byCategory.forEach { row -> BreakdownRow(row) }
                }
                Spacer(Modifier.height(24.dp))

                Text("By Vendor", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                VendorBreakdownList(state.byVendor)
            }
        }

        Spacer(Modifier.height(24.dp))
        OutlinedButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Back") }
    }
}
