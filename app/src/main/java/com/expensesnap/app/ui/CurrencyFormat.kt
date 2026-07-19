package com.expensesnap.app.ui

import com.expensesnap.app.data.Currency
import java.text.NumberFormat
import java.util.Locale

private val NUMBER: NumberFormat = NumberFormat.getNumberInstance(Locale.US).apply {
    minimumFractionDigits = 2
    maximumFractionDigits = 2
}

/**
 * Formats an amount in its currency for display. USD keeps the exact
 * "$1,234.56" shape v1 produced (so USD-only data renders unchanged), EUR
 * uses its unambiguous symbol, and COP is prefixed with its code — its "$"
 * sign would be indistinguishable from USD right next to it.
 */
fun formatAmount(amount: Double, currencyCode: String): String {
    val number = NUMBER.format(amount)
    return when (currencyCode) {
        Currency.USD.code -> "$$number"
        Currency.EUR.code -> "€$number"
        else -> "$currencyCode $number"
    }
}
