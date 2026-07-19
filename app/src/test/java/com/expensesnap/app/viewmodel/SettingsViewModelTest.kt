package com.expensesnap.app.viewmodel

import com.expensesnap.app.FakeSettingsRepository
import com.expensesnap.app.data.Currency
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FR-20/FR-21 settings gating. The critical property: the online-conversion
 * toggle can NEVER turn on without the user explicitly acknowledging the
 * network disclosure.
 */
class SettingsViewModelTest {

    private val repository = FakeSettingsRepository()
    private val viewModel = SettingsViewModel(repository)

    @Test
    fun defaults_bothTogglesOff_primaryUsd() {
        val settings = repository.settings.value
        assertFalse(settings.multiCurrencyEnabled)
        assertFalse(settings.onlineConversionEnabled)
        assertEquals(Currency.USD, settings.primaryCurrency)
    }

    @Test
    fun requestingOnlineConversion_raisesDisclosure_withoutEnabling() {
        viewModel.onOnlineConversionToggle(true)

        assertTrue(viewModel.disclosurePending)
        assertFalse(
            "the toggle must stay off until the disclosure is acknowledged",
            repository.settings.value.onlineConversionEnabled,
        )
    }

    @Test
    fun dismissingDisclosure_leavesOnlineConversionOff() {
        viewModel.onOnlineConversionToggle(true)
        viewModel.dismissDisclosure()

        assertFalse(viewModel.disclosurePending)
        assertFalse(repository.settings.value.onlineConversionEnabled)
    }

    @Test
    fun acknowledgingDisclosure_enablesOnlineConversion() {
        viewModel.onOnlineConversionToggle(true)
        viewModel.acknowledgeDisclosure()

        assertFalse(viewModel.disclosurePending)
        assertTrue(repository.settings.value.onlineConversionEnabled)
    }

    @Test
    fun turningOnlineConversionOff_isImmediate_noDisclosure() {
        repository.setOnlineConversionEnabled(true)

        viewModel.onOnlineConversionToggle(false)

        assertFalse(viewModel.disclosurePending)
        assertFalse(repository.settings.value.onlineConversionEnabled)
    }

    @Test
    fun multiCurrencyToggle_isIndependentOfOnlineConversion() {
        viewModel.setMultiCurrencyEnabled(true)

        val settings = repository.settings.value
        assertTrue(settings.multiCurrencyEnabled)
        assertFalse("enabling multi-currency must not enable networking",
            settings.onlineConversionEnabled)
    }

    @Test
    fun primaryCurrency_isSettable() {
        viewModel.setPrimaryCurrency(Currency.COP)
        assertEquals(Currency.COP, repository.settings.value.primaryCurrency)
    }

    @Test
    fun disclosure_namesTheDataThatLeavesAndTheDataThatNever() {
        val text = SettingsViewModel.NETWORK_DISCLOSURE
        assertTrue(text.contains("currency codes"))
        assertTrue(text.contains("transaction date"))
        assertTrue(text.contains("No receipt data"))
        assertTrue(text.contains("vendor names"))
    }
}
