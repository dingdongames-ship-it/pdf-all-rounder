package com.pdfallrounder.app.presentation.viewmodel

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pdfallrounder.app.data.premium.BillingManager
import com.pdfallrounder.app.data.premium.PremiumRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class BillingUiState(
    val isPremium: Boolean = false,
    val isEligibleForDiscount: Boolean = true,
    val first500PromoAvailable: Boolean = false,
    val trialStarted: Boolean = false,
    val isConnected: Boolean = false
)

class BillingViewModel(
    private val billingManager: BillingManager,
    private val premiumRepository: PremiumRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(BillingUiState())
    val uiState: StateFlow<BillingUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            premiumRepository.isPremiumOrTrial.collect { isPremium ->
                _uiState.value = _uiState.value.copy(isPremium = isPremium)
            }
        }
        viewModelScope.launch {
            premiumRepository.isEligibleForFirstTimeDiscount.collect { isEligible ->
                _uiState.value = _uiState.value.copy(isEligibleForDiscount = isEligible)
            }
        }
        viewModelScope.launch {
            premiumRepository.isFirst500PromoAvailable.collect { available ->
                _uiState.value = _uiState.value.copy(first500PromoAvailable = available)
            }
        }
        viewModelScope.launch {
            val started = premiumRepository.hasStartedTrial()
            _uiState.value = _uiState.value.copy(trialStarted = started)
        }
    }

    fun connect() {
        billingManager.connect()
        _uiState.value = _uiState.value.copy(isConnected = billingManager.isConnected)
    }

    fun disconnect() {
        billingManager.disconnect()
        _uiState.value = _uiState.value.copy(isConnected = false)
    }

    fun subscribeMonthly(activity: Activity) {
        val pid = if (_uiState.value.isEligibleForDiscount) 
            PremiumRepository.SUB_MONTHLY_DISCOUNTED 
        else 
            PremiumRepository.SUB_MONTHLY
        billingManager.launchPurchase(activity, pid)
    }

    fun subscribeYearly(activity: Activity) {
        val pid = if (_uiState.value.isEligibleForDiscount) 
            PremiumRepository.SUB_YEARLY_DISCOUNTED 
        else 
            PremiumRepository.SUB_YEARLY
        billingManager.launchPurchase(activity, pid)
    }

    fun startTrial() {
        viewModelScope.launch {
            if (premiumRepository.startTrial()) {
                _uiState.value = _uiState.value.copy(trialStarted = true)
            }
        }
    }

    fun claimFirst500() {
        viewModelScope.launch {
            premiumRepository.claimFirst500Promo()
        }
    }

    fun restorePurchases() {
        billingManager.restorePurchases()
    }
}
