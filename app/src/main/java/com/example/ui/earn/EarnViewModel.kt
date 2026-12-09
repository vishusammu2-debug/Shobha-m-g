package com.example.ui.earn

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.AetheronFirestoreRepository
import com.example.earn.EarnAccountingCalculator
import com.example.earn.EarnRepository
import com.example.earn.EarnScreenUiState
import com.example.earn.FetchSurveysResult
import com.example.earn.StartSurveyResult
import com.example.earn.SubmitWithdrawalResult
import com.example.earn.SurveyFeedState
import com.example.earn.WithdrawalActionState
import com.example.earn.WithdrawalRequestPayload
import com.example.model.EarnLedgerEntry
import com.example.model.EarnSummary
import com.example.model.PayoutMethod
import com.example.model.UserPreferences
import com.example.model.WithdrawalRecord
import com.example.model.WithdrawalStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.util.UUID

class EarnViewModel(
    private val currentUserId: String,
    private val firestoreRepository: AetheronFirestoreRepository,
    private val earnRepository: EarnRepository,
) : ViewModel() {

    private val _surveyFeedState = MutableStateFlow<SurveyFeedState>(SurveyFeedState.Loading)
    private val _withdrawalState = MutableStateFlow<WithdrawalActionState>(WithdrawalActionState.Idle)
    private val _activeLaunchUrl = MutableStateFlow<String?>(null)
    private val _statusBanner = MutableStateFlow<String?>(null)
    private var latestPrefs: UserPreferences = UserPreferences(userId = currentUserId)

    private val firestoreTupleFlow = combine(
        firestoreRepository.observeEarnSummary(currentUserId).catch { emit(EarnSummary(userId = currentUserId)) },
        firestoreRepository.observeEarnLedger(currentUserId).catch { emit(emptyList()) },
        firestoreRepository.observeWithdrawals(currentUserId).catch { emit(emptyList()) },
        firestoreRepository.observePreferences(currentUserId).catch { emit(UserPreferences(userId = currentUserId)) },
    ) { summary, ledger, withdrawals, prefs ->
        latestPrefs = prefs
        EarnFirestoreSnapshot(summary, ledger, withdrawals, prefs)
    }

    val uiState: StateFlow<EarnScreenUiState> = combine(
        firestoreTupleFlow,
        _surveyFeedState,
        _withdrawalState,
        _activeLaunchUrl,
        _statusBanner,
    ) { snap, feedState, withdrawState, launchUrl, banner ->
        val resolvedFeed = if (!snap.prefs.surveyConsentGranted && feedState is SurveyFeedState.Loaded) {
            SurveyFeedState.ConsentRequired
        } else {
            feedState
        }
        EarnScreenUiState(
            summary = snap.summary,
            ledger = snap.ledger,
            withdrawals = snap.withdrawals,
            surveyConsentGranted = snap.prefs.surveyConsentGranted,
            isBackendConfigured = earnRepository.isBackendConfigured(),
            surveyFeedState = resolvedFeed,
            withdrawalState = withdrawState,
            activeLaunchUrl = launchUrl,
            statusBanner = banner,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = EarnScreenUiState(
            isBackendConfigured = earnRepository.isBackendConfigured(),
        ),
    )

    init {
        refreshSurveys()
    }

    fun setSurveyConsent(granted: Boolean) {
        viewModelScope.launch {
            val updated = latestPrefs.copy(surveyConsentGranted = granted)
            firestoreRepository.savePreferences(updated).onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Failed to save survey consent preference."
            }
            if (granted) {
                refreshSurveys()
            } else {
                _surveyFeedState.value = SurveyFeedState.ConsentRequired
            }
        }
    }

    fun refreshSurveys() {
        viewModelScope.launch {
            if (!earnRepository.isBackendConfigured()) {
                _surveyFeedState.value = SurveyFeedState.ProviderNotConfigured(
                    "No authorized survey provider backend is connected yet. Configure PAYMENT_BACKEND_BASE_URL in Secrets and connect a verified survey partner to load live paid surveys."
                )
                return@launch
            }
            if (!latestPrefs.surveyConsentGranted) {
                _surveyFeedState.value = SurveyFeedState.ConsentRequired
                return@launch
            }
            _surveyFeedState.value = SurveyFeedState.Loading
            when (val res = earnRepository.fetchAvailableSurveys()) {
                is FetchSurveysResult.NotConfigured -> {
                    _surveyFeedState.value = SurveyFeedState.ProviderNotConfigured(
                        "Survey provider integration is pending server activation. No placeholder surveys or balances are displayed."
                    )
                }
                is FetchSurveysResult.Success -> {
                    _surveyFeedState.value = SurveyFeedState.Loaded(
                        surveys = res.response.surveys,
                        providerDisclosure = res.response.providerDisclosure,
                    )
                }
                is FetchSurveysResult.Error -> {
                    _surveyFeedState.value = SurveyFeedState.Error(res.message)
                }
            }
        }
    }

    fun startSurvey(surveyId: String) {
        viewModelScope.launch {
            when (
                val res = earnRepository.startSurveySession(
                    surveyId = surveyId,
                    consentGranted = latestPrefs.surveyConsentGranted,
                    locale = latestPrefs.languageCode,
                )
            ) {
                is StartSurveyResult.Success -> {
                    _activeLaunchUrl.value = res.session.surveyLaunchUrl
                }
                is StartSurveyResult.Error -> {
                    _statusBanner.value = res.message
                }
            }
        }
    }

    fun consumeLaunchUrl() {
        _activeLaunchUrl.value = null
    }

    fun submitWithdrawal(
        method: PayoutMethod,
        rupeesInput: String,
        upiId: String,
        accountNumber: String,
        ifsc: String,
        holderName: String,
    ) {
        if (_withdrawalState.value is WithdrawalActionState.Submitting) return

        val currentSnap = uiState.value
        val parsedPaise = try {
            val amountBd = BigDecimal(rupeesInput.trim())
            amountBd.multiply(BigDecimal.valueOf(100L)).toLong()
        } catch (_: Exception) {
            _withdrawalState.value = WithdrawalActionState.Rejected("Enter a valid withdrawal amount in ₹ (minimum ₹200).")
            return
        }

        val hasActive = currentSnap.withdrawals.any {
            val st = WithdrawalStatus.fromRaw(it.status)
            st == WithdrawalStatus.PENDING || st == WithdrawalStatus.PROCESSING
        }
        val check = EarnAccountingCalculator.evaluateWithdrawalEligibility(
            availablePaise = currentSnap.summary.availablePaise,
            requestedPaise = parsedPaise,
            estimatedProviderFeePaise = 0L,
            hasActiveWithdrawal = hasActive,
        )
        if (!check.eligible) {
            _withdrawalState.value = WithdrawalActionState.Rejected(
                check.reason ?: "Withdrawal request is not eligible."
            )
            return
        }

        when (method) {
            PayoutMethod.UPI -> {
                if (!EarnAccountingCalculator.isValidUpiId(upiId)) {
                    _withdrawalState.value = WithdrawalActionState.Rejected(
                        "Enter a valid UPI ID (e.g., name@bank) to receive payout. Never enter a UPI PIN or OTP."
                    )
                    return
                }
            }
            PayoutMethod.BANK -> {
                if (!EarnAccountingCalculator.isValidBankDetails(accountNumber, ifsc, holderName)) {
                    _withdrawalState.value = WithdrawalActionState.Rejected(
                        "Enter valid bank account number (9–18 digits), 11-character IFSC code, and account holder name."
                    )
                    return
                }
            }
        }

        _withdrawalState.value = WithdrawalActionState.Submitting
        val idempotencyKey = UUID.randomUUID().toString()
        val payload = WithdrawalRequestPayload(
            idempotencyKey = idempotencyKey,
            method = method.name,
            amountPaise = parsedPaise,
            upiId = if (method == PayoutMethod.UPI) upiId.trim() else null,
            bankAccountNumber = if (method == PayoutMethod.BANK) accountNumber.trim() else null,
            bankIfsc = if (method == PayoutMethod.BANK) ifsc.trim().uppercase() else null,
            accountHolderName = if (method == PayoutMethod.BANK) holderName.trim() else null,
        )

        viewModelScope.launch {
            when (val res = earnRepository.requestWithdrawal(payload)) {
                is SubmitWithdrawalResult.Success -> {
                    _withdrawalState.value = WithdrawalActionState.Submitted(res.response)
                }
                is SubmitWithdrawalResult.Error -> {
                    _withdrawalState.value = WithdrawalActionState.Rejected(res.message)
                }
            }
        }
    }

    fun resetWithdrawalState() {
        _withdrawalState.value = WithdrawalActionState.Idle
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    private data class EarnFirestoreSnapshot(
        val summary: EarnSummary,
        val ledger: List<EarnLedgerEntry>,
        val withdrawals: List<WithdrawalRecord>,
        val prefs: UserPreferences,
    )
}
