package com.example.ui.payment

import android.app.Activity
import android.content.Intent
import android.util.Log
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.AetheronFirestoreRepository
import com.example.model.PaymentReceipt
import com.example.model.PremiumEntitlement
import com.example.payment.CreatePaymentOrderResponse
import com.example.payment.GatewayCallResult
import com.example.payment.InstalledUpiApp
import com.example.payment.PREMIUM_PRICE_INR
import com.example.payment.PaymentFlowState
import com.example.payment.PaymentRepository
import com.example.payment.PremiumScreenUiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "PaymentViewModel"
private const val STOP_TIMEOUT_MS = 5000L

class PaymentViewModel(
    private val currentUserId: String,
    private val firestoreRepository: AetheronFirestoreRepository,
    private val paymentRepository: PaymentRepository,
) : ViewModel() {

    private val _flowState = MutableStateFlow<PaymentFlowState>(PaymentFlowState.Idle)
    private val _recurringConsent = MutableStateFlow(false)
    private val _upiApps = MutableStateFlow(paymentRepository.discoverEligibleUpiApps())

    private var activeIdempotencyKey: String? = null
    private var activeOrder: CreatePaymentOrderResponse? = null

    private val entitlementFlow = firestoreRepository.observePremiumEntitlement(currentUserId)
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing premium entitlement", fsErr ?: error)
            emit(PremiumEntitlement(active = false))
        }

    private val receiptsFlow = firestoreRepository.observePaymentReceipts(currentUserId)
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing payment receipts", fsErr ?: error)
            emit(emptyList())
        }

    val uiState: StateFlow<PremiumScreenUiState> = combine(
        entitlementFlow,
        receiptsFlow,
        _upiApps,
        _recurringConsent,
        _flowState,
    ) { entitlement, receipts, upiApps, consent, flow ->
        PremiumScreenUiState(
            entitlement = entitlement,
            receipts = receipts,
            eligibleUpiApps = upiApps,
            isBackendConfigured = paymentRepository.isBackendConfigured(),
            recurringConsentChecked = consent,
            flowState = flow,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = PremiumScreenUiState(
            eligibleUpiApps = _upiApps.value,
            isBackendConfigured = paymentRepository.isBackendConfigured(),
        ),
    )

    fun refreshEligibleUpiApps() {
        _upiApps.value = paymentRepository.discoverEligibleUpiApps()
    }

    fun setRecurringConsent(granted: Boolean) {
        _recurringConsent.value = granted
    }

    fun onUnlockPremiumClicked() {
        val currentFlow = _flowState.value
        if (currentFlow is PaymentFlowState.CreatingOrder ||
            currentFlow is PaymentFlowState.VerifyingServer ||
            currentFlow is PaymentFlowState.AwaitingGatewayApp
        ) {
            _flowState.value = PaymentFlowState.DuplicateAttemptBlocked(
                existingOrderId = activeOrder?.orderId ?: "pending",
                message = "A checkout attempt is already active. Please complete or check the current payment."
            )
            return
        }

        if (uiState.value.entitlement.active) {
            return
        }

        if (!paymentRepository.isBackendConfigured()) {
            _flowState.value = PaymentFlowState.GatewayNotConfigured(
                reason = "Payment collection is paused until your merchant payment gateway and HTTPS verification backend (PAYMENT_BACKEND_BASE_URL) are configured and verified. No unverified UPI transfers or client-side unlocks are allowed."
            )
            return
        }

        viewModelScope.launch {
            _flowState.value = PaymentFlowState.CreatingOrder
            val idempotencyKey = activeIdempotencyKey ?: UUID.randomUUID().toString().also {
                activeIdempotencyKey = it
            }

            when (val result = paymentRepository.createOrder(
                idempotencyKey = idempotencyKey,
                recurringConsentGranted = _recurringConsent.value,
            )) {
                is GatewayCallResult.Success -> {
                    val order = result.data
                    if (order.recurringBilling && !_recurringConsent.value) {
                        _flowState.value = PaymentFlowState.Failed(
                            message = "Customer consent is required before authorizing a recurring ₹$PREMIUM_PRICE_INR payment (${order.billingPeriodLabel}).",
                            retryable = true,
                        )
                        return@launch
                    }
                    activeOrder = order
                    _upiApps.value = paymentRepository.discoverEligibleUpiApps()
                    _flowState.value = PaymentFlowState.MethodSelection(
                        order = order,
                        eligibleUpiApps = _upiApps.value,
                    )
                }

                is GatewayCallResult.Duplicate -> {
                    _flowState.value = PaymentFlowState.DuplicateAttemptBlocked(
                        existingOrderId = result.existingOrderId,
                        message = result.message,
                    )
                }

                is GatewayCallResult.NetworkError -> {
                    _flowState.value = PaymentFlowState.NetworkFailure(result.message)
                }

                is GatewayCallResult.ServerError -> {
                    _flowState.value = PaymentFlowState.Failed(result.message)
                }
            }
        }
    }

    /**
     * Builds a gateway-authorized Intent ONLY from a server-verified upiIntentUri or checkoutUrl.
     * Never constructs a hardcoded or unverified UPI payee URI on the client.
     */
    fun buildAuthorizedGatewayIntent(
        order: CreatePaymentOrderResponse,
        selectedUpiApp: InstalledUpiApp? = null,
    ): Intent? {
        val upiUri = order.upiIntentUri?.trim()
        val checkoutUrl = order.checkoutUrl?.trim()

        return when {
            !upiUri.isNullOrBlank() && upiUri.startsWith("upi://pay", ignoreCase = true) -> {
                _flowState.value = PaymentFlowState.AwaitingGatewayApp(
                    order = order,
                    methodLabel = selectedUpiApp?.appLabel ?: "Eligible UPI App",
                )
                Intent(Intent.ACTION_VIEW, upiUri.toUri()).apply {
                    if (selectedUpiApp != null) {
                        setPackage(selectedUpiApp.packageName)
                    }
                }
            }

            !checkoutUrl.isNullOrBlank() && checkoutUrl.startsWith("https://", ignoreCase = true) -> {
                _flowState.value = PaymentFlowState.AwaitingGatewayApp(
                    order = order,
                    methodLabel = "${order.gatewayProvider} Checkout",
                )
                Intent(Intent.ACTION_VIEW, checkoutUrl.toUri())
            }

            else -> {
                _flowState.value = PaymentFlowState.Failed(
                    message = "Gateway did not provide a verified HTTPS checkout session or authorized UPI intent.",
                    retryable = false,
                )
                null
            }
        }
    }

    fun onGatewayActivityResult(resultCode: Int, data: Intent?) {
        val order = activeOrder
        if (order == null) {
            _flowState.value = PaymentFlowState.Idle
            return
        }

        val parsed = paymentRepository.parseUpiActivityResult(data)
        val rawStatus = parsed.rawStatus

        if (resultCode == Activity.RESULT_CANCELED && rawStatus.isBlank()) {
            _flowState.value = PaymentFlowState.Cancelled(
                message = "Payment was cancelled before completion. No premium features were activated."
            )
            activeIdempotencyKey = null
            return
        }

        val normalizedClientStatus = when {
            rawStatus == "SUCCESS" || rawStatus == "SUBMITTED" -> rawStatus
            rawStatus == "FAILURE" || rawStatus == "FAILED" -> "FAILED"
            resultCode == Activity.RESULT_OK -> "SUBMITTED"
            else -> "CANCELLED"
        }

        if (normalizedClientStatus == "CANCELLED") {
            _flowState.value = PaymentFlowState.Cancelled(
                message = "Payment was cancelled in the payment app."
            )
            activeIdempotencyKey = null
            return
        }

        verifyOrderWithBackend(
            order = order,
            gatewayPaymentId = parsed.txnId,
            gatewaySignature = data?.getStringExtra("gateway_signature"),
            upiTxnRef = parsed.txnRef,
            clientResultStatus = normalizedClientStatus,
        )
    }

    fun recheckOrderStatus(orderId: String) {
        viewModelScope.launch {
            _flowState.value = PaymentFlowState.VerifyingServer(orderId)
            when (val result = paymentRepository.checkOrderStatus(orderId)) {
                is GatewayCallResult.Success -> {
                    val status = result.data
                    when {
                        status.verified && status.status.equals("VERIFIED", ignoreCase = true) -> {
                            activeIdempotencyKey = null
                            activeOrder = null
                            _flowState.value = PaymentFlowState.VerifiedSuccess(
                                transactionRef = status.transactionRef ?: orderId,
                                verifiedPayeeName = uiState.value.receipts.firstOrNull()?.verifiedPayeeName
                                    ?: "Verified Merchant",
                                amountInr = PREMIUM_PRICE_INR,
                                billingPeriodLabel = uiState.value.entitlement.billingPeriodLabel,
                            )
                        }
                        status.status.equals("PENDING", ignoreCase = true) -> {
                            _flowState.value = PaymentFlowState.PendingVerification(
                                orderId = orderId,
                                message = status.message.ifBlank {
                                    "Payment is still pending bank/gateway webhook confirmation."
                                },
                            )
                        }
                        status.status.equals("CANCELLED", ignoreCase = true) -> {
                            activeIdempotencyKey = null
                            _flowState.value = PaymentFlowState.Cancelled(
                                status.message.ifBlank { "Payment was cancelled." }
                            )
                        }
                        else -> {
                            activeIdempotencyKey = null
                            _flowState.value = PaymentFlowState.VerificationFailed(
                                orderId = orderId,
                                message = status.message.ifBlank { "Payment could not be verified." }
                            )
                        }
                    }
                }
                is GatewayCallResult.NetworkError -> {
                    _flowState.value = PaymentFlowState.NetworkFailure(result.message)
                }
                is GatewayCallResult.ServerError -> {
                    _flowState.value = PaymentFlowState.VerificationFailed(orderId, result.message)
                }
                is GatewayCallResult.Duplicate -> Unit
            }
        }
    }

    private fun verifyOrderWithBackend(
        order: CreatePaymentOrderResponse,
        gatewayPaymentId: String?,
        gatewaySignature: String?,
        upiTxnRef: String?,
        clientResultStatus: String,
    ) {
        viewModelScope.launch {
            _flowState.value = PaymentFlowState.VerifyingServer(order.orderId)
            when (val result = paymentRepository.verifyPaymentOnServer(
                order = order,
                gatewayPaymentId = gatewayPaymentId,
                gatewaySignature = gatewaySignature,
                upiTxnRef = upiTxnRef,
                clientResultStatus = clientResultStatus,
            )) {
                is GatewayCallResult.Success -> {
                    val verification = result.data
                    when {
                        verification.verified && verification.status.equals("VERIFIED", ignoreCase = true) -> {
                            activeIdempotencyKey = null
                            activeOrder = null
                            _flowState.value = PaymentFlowState.VerifiedSuccess(
                                transactionRef = verification.transactionRef ?: order.orderId,
                                verifiedPayeeName = verification.verifiedPayeeName ?: order.verifiedPayeeName,
                                amountInr = verification.amountInr,
                                billingPeriodLabel = order.billingPeriodLabel,
                            )
                        }
                        verification.status.equals("PENDING", ignoreCase = true) -> {
                            _flowState.value = PaymentFlowState.PendingVerification(
                                orderId = order.orderId,
                                message = verification.message.ifBlank {
                                    "Payment submitted. Waiting for server webhook confirmation."
                                }
                            )
                        }
                        verification.status.equals("CANCELLED", ignoreCase = true) -> {
                            activeIdempotencyKey = null
                            _flowState.value = PaymentFlowState.Cancelled(
                                verification.message.ifBlank { "Payment cancelled." }
                            )
                        }
                        verification.status.equals("FAILED", ignoreCase = true) -> {
                            activeIdempotencyKey = null
                            _flowState.value = PaymentFlowState.Failed(
                                message = verification.message.ifBlank { "Payment failed at gateway." },
                                retryable = true,
                            )
                        }
                        else -> {
                            _flowState.value = PaymentFlowState.VerificationFailed(
                                orderId = order.orderId,
                                message = verification.message.ifBlank {
                                    "Server signature verification failed."
                                }
                            )
                        }
                    }
                }
                is GatewayCallResult.NetworkError -> {
                    _flowState.value = PaymentFlowState.PendingVerification(
                        orderId = order.orderId,
                        message = result.message,
                    )
                }
                is GatewayCallResult.ServerError -> {
                    _flowState.value = PaymentFlowState.VerificationFailed(
                        orderId = order.orderId,
                        message = result.message,
                    )
                }
                is GatewayCallResult.Duplicate -> {
                    _flowState.value = PaymentFlowState.DuplicateAttemptBlocked(
                        existingOrderId = result.existingOrderId,
                        message = result.message,
                    )
                }
            }
        }
    }

    fun resetFlowState() {
        if (_flowState.value !is PaymentFlowState.VerifyingServer) {
            _flowState.value = PaymentFlowState.Idle
        }
    }
}
