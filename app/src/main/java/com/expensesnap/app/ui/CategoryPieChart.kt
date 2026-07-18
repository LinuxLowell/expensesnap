package com.expensesnap.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import com.expensesnap.app.viewmodel.DashboardViewModel.CategorySlice
import com.github.mikephil.charting.charts.PieChart
import com.github.mikephil.charting.components.Legend
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import com.github.mikephil.charting.formatter.ValueFormatter
import java.text.NumberFormat
import java.util.Locale

// Distinct, colorblind-friendlier palette (Tableau 10); slices cycle
// through it in descending-amount order.
private val SLICE_COLORS = listOf(
    0xFF4E79A7, 0xFFF28E2B, 0xFFE15759, 0xFF76B7B2, 0xFF59A14F,
    0xFFEDC948, 0xFFB07AA1, 0xFFFF9DA7, 0xFF9C755F, 0xFFBAB0AC,
).map { it.toInt() }

private val CURRENCY = NumberFormat.getCurrencyInstance(Locale.US)

/**
 * Category-segmented spending pie chart (FR-13), an [AndroidView] wrapper
 * around MPAndroidChart. Touch is disabled — per-transaction drill-down
 * (FR-15) is deferred past v1. The chart's content description spells out
 * every slice, which also lets UI tests verify the segments match the
 * ViewModel's totals.
 */
@Composable
fun CategoryPieChart(
    slices: List<CategorySlice>,
    modifier: Modifier = Modifier,
) {
    val description = sliceSummary(slices)
    AndroidView(
        modifier = modifier
            .testTag("category-pie-chart")
            .semantics { contentDescription = description },
        factory = { context ->
            PieChart(context).apply {
                this.description.isEnabled = false
                setTouchEnabled(false)
                isDrawHoleEnabled = true
                holeRadius = 45f
                transparentCircleRadius = 50f
                setDrawEntryLabels(false)
                legend.apply {
                    isEnabled = true
                    orientation = Legend.LegendOrientation.HORIZONTAL
                    horizontalAlignment = Legend.LegendHorizontalAlignment.CENTER
                    verticalAlignment = Legend.LegendVerticalAlignment.BOTTOM
                    isWordWrapEnabled = true
                }
            }
        },
        update = { chart ->
            val dataSet = PieDataSet(
                slices.map { PieEntry(it.amount.toFloat(), it.name) },
                "",
            ).apply {
                colors = SLICE_COLORS
                valueTextSize = 12f
                valueFormatter = object : ValueFormatter() {
                    override fun getFormattedValue(value: Float): String =
                        CURRENCY.format(value.toDouble())
                }
            }
            chart.data = PieData(dataSet)
            chart.invalidate()
        },
    )
}

/** One-line accessibility summary, e.g. "Groceries: $30.00; Uncategorized: $12.50". */
fun sliceSummary(slices: List<CategorySlice>): String =
    slices.joinToString("; ") { "${it.name}: ${CURRENCY.format(it.amount)}" }
