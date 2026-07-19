package com.expensesnap.app.ocr

import com.expensesnap.app.data.Currency
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CurrencyDetectorTest {

    @Test
    fun explicitIsoCodes_detect() {
        assertEquals(Currency.USD, CurrencyDetector.detect("TOTAL 12.99 USD"))
        assertEquals(Currency.EUR, CurrencyDetector.detect("Gesamt EUR 44,90"))
        assertEquals(Currency.COP, CurrencyDetector.detect("TOTAL COP 45.000"))
    }

    @Test
    fun distinctiveSymbols_detect() {
        assertEquals(Currency.EUR, CurrencyDetector.detect("CAFÉ MADRID\nTotal €7.50"))
        assertEquals(Currency.USD, CurrencyDetector.detect("US$ 30.00 amount due"))
        assertEquals(Currency.COP, CurrencyDetector.detect("Supermercado\nTOTAL COL$ 89.900"))
    }

    /**
     * FR-20: a bare "$" is used by both USD and COP receipts. The detector
     * must refuse to guess — the review screen then prompts the user.
     */
    @Test
    fun bareDollarSign_isAmbiguous_returnsNull() {
        assertNull(CurrencyDetector.detect("CORNER MARKET\n07/12/2026\nTOTAL $12.67"))
    }

    @Test
    fun noCurrencyMarkerAtAll_returnsNull() {
        assertNull(CurrencyDetector.detect("CORNER MARKET\n07/12/2026\nTOTAL 12.67"))
        assertNull(CurrencyDetector.detect(""))
    }

    /** Conflicting explicit markers are as ambiguous as no marker. */
    @Test
    fun conflictingMarkers_returnNull() {
        assertNull(CurrencyDetector.detect("Charged in COP, billed as USD equivalent"))
    }

    @Test
    fun codeInsideAnotherWord_doesNotFalselyMatch() {
        // "coping"/"used" must not read as COP/USD.
        assertNull(CurrencyDetector.detect("coping strategies used daily"))
    }
}
