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
import com.expensesnap.app.data.Currency
import com.expensesnap.app.viewmodel.ReportsViewModel.ReportRow

/**
 * Vendor totals for the selected report period (FR-16), sorted by amount
 * descending (the ViewModel emits them pre-sorted). Amounts are denominated
 * in [currencyCode] (the primary currency).
 */
@Composable
fun VendorBreakdownList(
    vendors: List<ReportRow>,
    modifier: Modifier = Modifier,
    currencyCode: String = Currency.USD.code,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        vendors.forEach { row -> BreakdownRow(row, currencyCode) }
    }
}

/** One name/amount report line; shared by the category and vendor breakdowns. */
@Composable
fun BreakdownRow(row: ReportRow, currencyCode: String = Currency.USD.code) {
    Row(modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 12.dp)) {
        Text(
            text = row.name,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = formatAmount(row.amount, currencyCode),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
    HorizontalDivider()
}
