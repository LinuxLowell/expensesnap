package com.expensesnap.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.expensesnap.app.viewmodel.ReportsViewModel.ReportRow
import java.text.NumberFormat
import java.util.Locale

private val CURRENCY = NumberFormat.getCurrencyInstance(Locale.US)

/**
 * Vendor totals for the selected report period (FR-16), sorted by amount
 * descending (the ViewModel emits them pre-sorted).
 */
@Composable
fun VendorBreakdownList(
    vendors: List<ReportRow>,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        vendors.forEach { row -> BreakdownRow(row) }
    }
}

/** One name/amount report line; shared by the category and vendor breakdowns. */
@Composable
fun BreakdownRow(row: ReportRow) {
    Row(modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 12.dp)) {
        Text(
            text = row.name,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = CURRENCY.format(row.amount),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
    HorizontalDivider()
}
