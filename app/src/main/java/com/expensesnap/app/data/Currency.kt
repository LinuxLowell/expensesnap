package com.expensesnap.app.data

/**
 * Currencies supported by the multi-currency feature (FR-20). The list is
 * deliberately closed: detection, conversion, and the pickers all offer
 * exactly these three, and every stored expense/rate references one of these
 * ISO 4217 codes.
 */
enum class Currency(val code: String, val symbol: String, val displayName: String) {
    USD("USD", "$", "US Dollar"),
    EUR("EUR", "€", "Euro"),
    COP("COP", "$", "Colombian Peso");

    override fun toString(): String = code

    companion object {
        /** All supported currencies, in picker display order. */
        val SUPPORTED: List<Currency> = entries

        fun fromCode(code: String?): Currency? = entries.firstOrNull { it.code == code }
    }
}
