package com.example.payment

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.net.toUri
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.io.IOException
import java.util.UUID

private const val TAG = "PaymentRepository"
const val PREMIUM_PRICE_INR = 19

sealed interface GatewayCallResult<out T> {
    data class Success<T>(val data: T) : GatewayCallResult<T>
    data class Duplicate(val existingOrderId: String, val message: String) : GatewayCallResult<Nothing>
    data class NetworkError(val message: String) : GatewayCallResult<Nothing>
    data class ServerError(val code: Int, val message: String) : GatewayCallResult<Nothing>
}

class PaymentRepository(
    private val context: Context,
    private val auth: FirebaseAuth = Firebase.auth,
    private val apiService: PaymentApiService? = PaymentApiFactory.createIfConfigured(),
) {
    private val appContext = context.applicationContext

    fun isBackendConfigured(): Boolean =
        apiService != null && PaymentApiFactory.isValidHttpsBackendUrl(BuildConfig.PAYMENT_BACKEND_BASE_URL)

    /**
     * Discovers installed UPI apps eligible to handle verified gateway UPI intents,
     * using least-privilege <queries> manifest declarations (no QUERY_ALL_PACKAGES).
     */
    fun discoverEligibleUpiApps(): List<InstalledUpiApp> {
        return try {
            val probeIntent = Intent(Intent.ACTION_VIEW, "upi://pay".toUri())
            val pm = appContext.packageManager
            val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    probeIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(probeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            }
            resolveInfos.mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                val label = info.loadLabel(pm).toString().takeIf { it.isNotBlank() } ?: pkg
                InstalledUpiApp(packageName = pkg, appLabel = label)
            }.distinctBy { it.packageName }.sortedBy { it.appLabel }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to query UPI apps", e)
            emptyList()
        }
    }

    private suspend fun fetchBearerToken(): String {
        val user = auth.currentUser
            ?: throw IllegalStateException("Google Sign-In is required before initiating payment.")
        val tokenResult = user.getIdToken(false).await()
        val token = tokenResult.token
        require(!token.isNullOrBlank()) { "Failed to obtain Firebase ID token." }
        return "Bearer $token"
    }

    suspend fun createOrder(
        idempotencyKey: String = UUID.randomUUID().toString(),
        recurringConsentGranted: Boolean,
    ): GatewayCallResult<CreatePaymentOrderResponse> {
        val api = apiService
            ?: return GatewayCallResult.ServerError(
                503,
                "Payment gateway backend is not configured yet."
            )

        return try {
            val bearer = fetchBearerToken()
            val response = api.createOrder(
                bearerToken = bearer,
                idempotencyKey = idempotencyKey,
                request = CreatePaymentOrderRequest(
                    planId = "aetheron_premium_19",
                    idempotencyKey = idempotencyKey,
                    recurringConsentGranted = recurringConsentGranted,
                )
            )
            when {
                response.code() == 409 -> {
                    val body = response.body()
                    GatewayCallResult.Duplicate(
                        existingOrderId = body?.duplicateOfOrderId ?: "existing_order",
                        message = "A payment attempt is already in progress for this account. Check status before retrying."
                    )
                }
                response.isSuccessful -> {
                    val order = response.body()
                    if (order == null ||
                        order.amountInr != PREMIUM_PRICE_INR ||
                        order.verifiedPayeeName.isBlank() ||
                        order.orderId.isBlank()
                    ) {
                        GatewayCallResult.ServerError(
                            502,
                            "Payment server returned an invalid or unverified order response."
                        )
                    } else {
                        GatewayCallResult.Success(order)
                    }
                }
                else -> GatewayCallResult.ServerError(
                    response.code(),
                    "Unable to create payment order (HTTP ${response.code()})."
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Log.e(TAG, "Network error creating payment order", e)
            GatewayCallResult.NetworkError("Network unavailable while creating payment order. Please check your connection.")
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error creating payment order", e)
            GatewayCallResult.ServerError(500, e.localizedMessage ?: "Failed to create payment order.")
        }
    }

    suspend fun verifyPaymentOnServer(
        order: CreatePaymentOrderResponse,
        gatewayPaymentId: String?,
        gatewaySignature: String?,
        upiTxnRef: String?,
        clientResultStatus: String,
    ): GatewayCallResult<VerifyPaymentResponse> {
        val api = apiService
            ?: return GatewayCallResult.ServerError(503, "Payment backend not configured.")

        return try {
            val bearer = fetchBearerToken()
            val response = api.verifyPayment(
                bearerToken = bearer,
                request = VerifyPaymentRequest(
                    orderId = order.orderId,
                    gatewayOrderId = order.gatewayOrderId,
                    gatewayPaymentId = gatewayPaymentId,
                    gatewaySignature = gatewaySignature,
                    upiTxnRef = upiTxnRef,
                    clientResultStatus = clientResultStatus,
                )
            )
            if (response.isSuccessful) {
                val body = response.body()
                if (body == null) {
                    GatewayCallResult.ServerError(502, "Empty verification response from server.")
                } else {
                    GatewayCallResult.Success(body)
                }
            } else {
                GatewayCallResult.ServerError(
                    response.code(),
                    "Server payment verification failed (HTTP ${response.code()})."
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Log.e(TAG, "Network error verifying payment", e)
            GatewayCallResult.NetworkError("Network interrupted during verification. Use Check Status to re-verify.")
        } catch (e: Exception) {
            Log.e(TAG, "Payment verification error", e)
            GatewayCallResult.ServerError(500, e.localizedMessage ?: "Payment verification error.")
        }
    }

    suspend fun checkOrderStatus(orderId: String): GatewayCallResult<PaymentStatusResponse> {
        val api = apiService
            ?: return GatewayCallResult.ServerError(503, "Payment backend not configured.")

        return try {
            val bearer = fetchBearerToken()
            val response = api.getOrderStatus(bearer, orderId)
            val body = response.body()
            if (response.isSuccessful && body != null) {
                GatewayCallResult.Success(body)
            } else {
                GatewayCallResult.ServerError(
                    response.code(),
                    "Unable to retrieve order status (HTTP ${response.code()})."
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            GatewayCallResult.NetworkError("Network error checking payment status.")
        } catch (e: Exception) {
            GatewayCallResult.ServerError(500, e.localizedMessage ?: "Status check failed.")
        }
    }

    /**
     * Parses standard UPI app Intent response extras cleanly without trusting client result alone.
     */
    fun parseUpiActivityResult(data: Intent?): ParsedUpiResponse {
        val rawResponse = data?.getStringExtra("response").orEmpty()
        val pairs = rawResponse.split("&").mapNotNull { segment ->
            val parts = segment.split("=", limit = 2)
            if (parts.size == 2) parts[0].lowercase() to parts[1] else null
        }.toMap()
        val statusRaw = (pairs["status"] ?: data?.getStringExtra("Status") ?: "").uppercase()
        val txnRef = pairs["txnref"] ?: pairs["approvalrefno"]
        val txnId = pairs["txnid"]
        return ParsedUpiResponse(
            rawStatus = statusRaw,
            txnRef = txnRef,
            txnId = txnId,
        )
    }

    data class ParsedUpiResponse(
        val rawStatus: String,
        val txnRef: String?,
        val txnId: String?,
    )
}
