package com.expensesnap.app.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.expensesnap.app.viewmodel.DashboardViewModel.Period

/**
 * Week / Month / Year segmented control (FR-14), shared by the dashboard,
 * the expense list, and reports (which offers only a subset via [periods]).
 */
@Composable
fun PeriodSelector(
    selected: Period,
    onSelect: (Period) -> Unit,
    periods: List<Period> = Period.entries,
) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        periods.forEachIndexed { index, period ->
            SegmentedButton(
                selected = selected == period,
                onClick = { onSelect(period) },
                shape = SegmentedButtonDefaults.itemShape(
                    index = index,
                    count = periods.size,
                ),
                modifier = Modifier.testTag("period-${period.label}"),
            ) { Text(period.label) }
        }
    }
}
