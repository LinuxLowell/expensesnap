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
import com.expensesnap.app.viewmodel.DashboardViewModel
import com.expensesnap.app.viewmodel.DashboardViewModel.Period

/**
 * Spending dashboard (FR-13/FR-14): opens on the current week's total and
 * category pie chart, with a Week/Month/Year selector that recalculates
 * both. A period with no expenses shows [EmptyStateView] instead.
 * "View All Expenses" opens the expense list scoped to the period currently
 * on screen (FR-17).
 *
 * Multi-currency (FR-20/FR-21): the total and pie chart are always in the
 * primary currency; expenses that can't be converted yet are excluded and
 * called out below the chart, never silently mixed in.
 */
@Composable
fun DashboardScreen(
    onCaptureReceipt: () -> Unit,
    onViewAllExpenses: (Period) -> Unit,
    onViewReports: () -> Unit,
    onBack: () -> Unit,
    viewModel: DashboardViewModel = viewModel(factory = DashboardViewModel.Factory),
) {
    val state by viewModel.state.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
    ) {
        Text("Dashboard", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))

        PeriodSelector(
            selected = state.period,
            onSelect = viewModel::onPeriodChange,
        )
        Spacer(Modifier.height(24.dp))

        when {
            !state.loaded -> Unit // first database emission is imminent

            state.slices.isEmpty() -> EmptyStateView(onCaptureReceipt)

            else -> Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = formatAmount(state.total, state.primaryCurrency.code),
                    style = MaterialTheme.typography.displaySmall,
                    modifier = Modifier.testTag("dashboard-total"),
                )
                Text(
                    text = "Total spent · ${state.period.summaryLabel}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                CategoryPieChart(
                    slices = state.slices,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp),
                )
            }
        }

        if (state.unconvertedCount > 0) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "${state.unconvertedCount} expense" +
                    (if (state.unconvertedCount == 1) "" else "s") +
                    " in another currency " +
                    (if (state.unconvertedCount == 1) "is" else "are") +
                    " not included — no exchange rate to " +
                    "${state.primaryCurrency.code} yet. Open the expense to " +
                    "retry or enter a rate.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("dashboard-unconverted-note"),
            )
        }

        Spacer(Modifier.height(24.dp))
        OutlinedButton(
            onClick = { onViewAllExpenses(state.period) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("view-all-expenses"),
        ) { Text("View All Expenses") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onViewReports,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("View Reports") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Back") }
    }
}
