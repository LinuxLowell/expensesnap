package com.expensesnap.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.expensesnap.app.data.ExpenseEntity
import com.expensesnap.app.viewmodel.DashboardViewModel.Period
import com.expensesnap.app.viewmodel.ExpenseListViewModel

/**
 * All saved expenses in the selected period (FR-17), most recent first, with
 * the same Week/Month/Year selector as the dashboard. Tapping a row opens
 * the edit screen; each row's Delete goes through a confirmation dialog —
 * never a silent delete.
 *
 * Multi-currency: each row shows the ORIGINAL amount in its own currency
 * (that is the auditable truth of the receipt), with the stored converted
 * amount as a secondary "≈" line when one exists. USD-only data renders
 * exactly as it did before the feature existed.
 */
@Composable
fun ExpenseListScreen(
    initialPeriod: Period,
    onEditExpense: (expenseId: String) -> Unit,
    onBack: () -> Unit,
    viewModel: ExpenseListViewModel =
        viewModel(factory = ExpenseListViewModel.factory(initialPeriod)),
) {
    val state by viewModel.state.collectAsState()
    var pendingDelete by remember { mutableStateOf<ExpenseEntity?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
    ) {
        Text("Expenses", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))

        PeriodSelector(
            selected = state.period,
            onSelect = viewModel::onPeriodChange,
        )
        Spacer(Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when {
                !state.loaded -> Unit // first database emission is imminent

                state.rows.isEmpty() -> Text(
                    text = "No expenses in this period.",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(vertical = 48.dp)
                        .testTag("expense-list-empty"),
                )

                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(state.rows, key = { it.expense.id }) { row ->
                        ExpenseRowItem(
                            row = row,
                            onClick = { onEditExpense(row.expense.id) },
                            onDelete = { pendingDelete = row.expense },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        OutlinedButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Back") }
    }

    pendingDelete?.let { expense ->
        AlertDialog(
            modifier = Modifier.testTag("delete-expense-dialog"),
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete expense?") },
            text = {
                Text(
                    "This permanently deletes ${expense.vendor} " +
                        "(${formatAmount(expense.amount, expense.currency)}, " +
                        "${formatUtcDate(expense.date)})."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.delete(expense)
                        pendingDelete = null
                    },
                    modifier = Modifier.testTag("confirm-delete-expense"),
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            },
        )
    }
}

/** One expense line: vendor over date · category, amount, and a Delete action. */
@Composable
private fun ExpenseRowItem(
    row: ExpenseListViewModel.ExpenseRow,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val expense = row.expense
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("expense-row-${expense.id}")
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(expense.vendor, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = "${formatUtcDate(expense.date)} · ${row.categoryName}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = formatAmount(expense.amount, expense.currency),
                style = MaterialTheme.typography.bodyLarge,
            )
            val converted = expense.convertedAmount
            val convertedTo = expense.convertedTo
            if (converted != null && convertedTo != null && convertedTo != expense.currency) {
                Text(
                    text = "≈ ${formatAmount(converted, convertedTo)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        TextButton(
            onClick = onDelete,
            modifier = Modifier.testTag("delete-expense-${expense.id}"),
        ) { Text("Delete") }
    }
}
