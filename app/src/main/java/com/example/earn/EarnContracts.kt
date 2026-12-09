package com.example.earn

import com.example.model.EarnLedgerEntry
import com.example.model.EarnSummary
import com.example.model.WithdrawalRecord
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class SurveyOfferDto(
    val surveyId: String,
    val title: String,
    val providerName: String,
    val estimatedMinutes: Int,
    val grossRewardPaise: Long,
    val estimatedUserSharePaise: Long,
    val userSharePercent: Int,
    val expiryIso: String? = null,
)

@JsonClass(generateAdapter = true)
data class SurveysListResponse(
    val configured: Boolean = true,
    val providerDisclosure: String = "",
    val surveys: List<SurveyOfferDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class StartSurveySessionRequest(
    val consentGranted: Boolean,
    val locale: String,
)

@JsonClass(generateAdapter = true)
data class StartSurveySessionResponse(
    val sessionId: String,
    val surveyLaunchUrl: String,
    val providerName: String,
)

@JsonClass(generateAdapter = true)
data class WithdrawalRequestPayload(
    val idempotencyKey: String,
    val method: String, // "UPI" or "BANK"
    val amountPaise: Long,
    val upiId: String? = null,
    val bankAccountNumber: String? = null,
    val bankIfsc: String? = null,
    val accountHolderName: String? = null,
)

@JsonClass(generateAdapter = true)
data class WithdrawalApiResponse(
    val withdrawalId: String,
    val status: String,
    val amountPaise: Long,
    val providerFeePaise: Long = 0L,
    val netPayoutPaise: Long,
    val transactionRef: String? = null,
    val message: String = "",
)

sealed interface SurveyFeedState {
    data object Loading : SurveyFeedState
    data class ProviderNotConfigured(val message: String) : SurveyFeedState
    data object ConsentRequired : SurveyFeedState
    data class Loaded(
        val surveys: List<SurveyOfferDto>,
        val providerDisclosure: String,
    ) : SurveyFeedState
    data class Error(val message: String) : SurveyFeedState
}

sealed interface WithdrawalActionState {
    data object Idle : WithdrawalActionState
    data object Submitting : WithdrawalActionState
    data class Submitted(val record: WithdrawalApiResponse) : WithdrawalActionState
    data class Rejected(val message: String) : WithdrawalActionState
}

data class EarnScreenUiState(
    val summary: EarnSummary = EarnSummary(),
    val ledger: List<EarnLedgerEntry> = emptyList(),
    val withdrawals: List<WithdrawalRecord> = emptyList(),
    val surveyConsentGranted: Boolean = false,
    val isBackendConfigured: Boolean = false,
    val surveyFeedState: SurveyFeedState = SurveyFeedState.ProviderNotConfigured(""),
    val withdrawalState: WithdrawalActionState = WithdrawalActionState.Idle,
    val activeLaunchUrl: String? = null,
    val statusBanner: String? = null,
)
