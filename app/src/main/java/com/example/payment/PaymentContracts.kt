package com.example.payment

import com.example.model.PaymentReceipt
import com.example.model.PremiumEntitlement
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class CreatePaymentOrderRequest(
    val planId: String = "aetheron_premium_19",
    val idempotencyKey: String,
    val recurringConsentGranted: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class SupportedMethodDto(
    val code: String,
    val label: String,
    val description: String = "",
)

@JsonClass(generateAdapter = true)
data class CreatePaymentOrderResponse(
    val orderId: String,
    val gatewayOrderId: String,
    val gatewayProvider: String,
    val verifiedPayeeName: String,
    val amountInr: Int,
    val currency: String,
    val billingPeriodLabel: String = "",
    val recurringBilling: Boolean = false,
    val supportedMethods: List<SupportedMethodDto> = emptyList(),
    val upiIntentUri: String? = null,
    val checkoutUrl: String? = null,
    val duplicateOfOrderId: String? = null,
)

@JsonClass(generateAdapter = true)
data class VerifyPaymentRequest(
    val orderId: String,
    val gatewayOrderId: String,
    val gatewayPaymentId: String? = null,
    val gatewaySignature: String? = null,
    val upiTxnRef: String? = null,
    val clientResultStatus: String,
)

@JsonClass(generateAdapter = true)
data class VerifyPaymentResponse(
    val orderId: String,
    val status: String,
    val verified: Boolean,
    val transactionRef: String? = null,
    val verifiedPayeeName: String? = null,
    val amountInr: Int = 19,
    val refundStatus: String = "NONE",
    val message: String = "",
)

@JsonClass(generateAdapter = true)
data class PaymentStatusResponse(
    val orderId: String,
    val status: String,
    val verified: Boolean,
    val transactionRef: String? = null,
    val refundStatus: String = "NONE",
    val message: String = "",
)

data class InstalledUpiApp(
    val packageName: String,
    val appLabel: String,
)

sealed interface PaymentFlowState {
    data object Idle : PaymentFlowState

    data class GatewayNotConfigured(
        val reason: String,
    ) : PaymentFlowState

    data object CreatingOrder : PaymentFlowState

    data class MethodSelection(
        val order: CreatePaymentOrderResponse,
        val eligibleUpiApps: List<InstalledUpiApp>,
    ) : PaymentFlowState

    data class AwaitingGatewayApp(
        val order: CreatePaymentOrderResponse,
        val methodLabel: String,
    ) : PaymentFlowState

    data class VerifyingServer(
        val orderId: String,
    ) : PaymentFlowState

    data class VerifiedSuccess(
        val transactionRef: String,
        val verifiedPayeeName: String,
        val amountInr: Int,
        val billingPeriodLabel: String,
    ) : PaymentFlowState

    data class PendingVerification(
        val orderId: String,
        val message: String,
    ) : PaymentFlowState

    data class Cancelled(
        val message: String,
    ) : PaymentFlowState

    data class Failed(
        val message: String,
        val retryable: Boolean = true,
    ) : PaymentFlowState

    data class VerificationFailed(
        val orderId: String,
        val message: String,
    ) : PaymentFlowState

    data class DuplicateAttemptBlocked(
        val existingOrderId: String,
        val message: String,
    ) : PaymentFlowState

    data class NetworkFailure(
        val message: String,
    ) : PaymentFlowState
}

data class PremiumScreenUiState(
    val entitlement: PremiumEntitlement = PremiumEntitlement(),
    val receipts: List<PaymentReceipt> = emptyList(),
    val eligibleUpiApps: List<InstalledUpiApp> = emptyList(),
    val isBackendConfigured: Boolean = false,
    val recurringConsentChecked: Boolean = false,
    val flowState: PaymentFlowState = PaymentFlowState.Idle,
)
