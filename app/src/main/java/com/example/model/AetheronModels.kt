package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserPreferences(
    @DocumentId val id: String = "",
    val userId: String = "",
    val languageCode: String = "en-IN",
    val selectedVoiceId: String = VoiceProfile.CURATED_VOICES.first().id,
    val autoSpeakEnabled: Boolean = true,
    val wakePhraseEnabled: Boolean = false,
    val floatingBubbleEnabled: Boolean = true,
    val surveyConsentGranted: Boolean = false,
    val speechRate: Double = 1.0,
    val speechPitch: Double = 1.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user",
    val text: String = "",
    val languageCode: String = "en-IN",
    val hasImageAttachment: Boolean = false,
    val attachmentLabel: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UsageQuota(
    @DocumentId val id: String = "",
    val userId: String = "",
    val imagesGenerated: Int = 0,
    val uploadsUsed: Int = 0,
    val imageLimit: Int = DEFAULT_FREE_IMAGE_LIMIT,
    val uploadLimit: Int = DEFAULT_FREE_UPLOAD_LIMIT,
    val questionsUsed: Int = 0,
    val questionLimit: Int = 0,
    val billingPeriodLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    companion object {
        const val DEFAULT_FREE_IMAGE_LIMIT = 10
        const val DEFAULT_FREE_UPLOAD_LIMIT = 10
    }
}

@Keep
@IgnoreExtraProperties
data class UsageEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val eventType: String = "IMAGE_GEN",
    val requestId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

data class GeneratedImageItem(
    val id: String,
    val prompt: String,
    val filePath: String,
    val createdAtEpochMs: Long,
    val width: Int,
    val height: Int,
)

enum class SubscriptionStatus {
    ACTIVE, CANCELLED, INACTIVE, PENDING;

    companion object {
        fun fromRaw(raw: String?): SubscriptionStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INACTIVE
    }
}

enum class PaymentVerificationStatus {
    VERIFIED, PENDING, FAILED, CANCELLED, REFUNDED;

    companion object {
        fun fromRaw(raw: String?): PaymentVerificationStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

enum class RefundStatus {
    NONE, REQUESTED, PROCESSED, FAILED;

    companion object {
        fun fromRaw(raw: String?): RefundStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NONE
    }
}

@Keep
@IgnoreExtraProperties
data class PremiumEntitlement(
    @DocumentId val id: String = "",
    val active: Boolean = false,
    val planId: String = "aetheron_premium_19",
    val amountInr: Long = 19L,
    val billingPeriodLabel: String = "",
    val recurringConsentGranted: Boolean = false,
    val subscriptionStatus: String = SubscriptionStatus.INACTIVE.name,
    val cancellationInfo: String = "",
    val latestReceiptId: String = "",
    @ServerTimestamp val verifiedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PaymentReceipt(
    @DocumentId val id: String = "",
    val userId: String = "",
    val orderId: String = "",
    val gatewayOrderId: String = "",
    val gatewayPaymentId: String = "",
    val transactionRef: String = "",
    val verifiedPayeeName: String = "",
    val paymentMethod: String = "",
    val amountInr: Long = 19L,
    val currency: String = "INR",
    val status: String = PaymentVerificationStatus.PENDING.name,
    val refundStatus: String = RefundStatus.NONE.name,
    val billingPeriodLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val verifiedAt: Timestamp? = null,
)

enum class EarnTransactionStatus {
    PENDING, APPROVED, REJECTED, PAID;

    companion object {
        fun fromRaw(raw: String?): EarnTransactionStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

enum class PayoutMethod {
    UPI, BANK;

    companion object {
        fun fromRaw(raw: String?): PayoutMethod =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UPI
    }
}

enum class WithdrawalStatus {
    PENDING, PROCESSING, COMPLETED, FAILED;

    companion object {
        fun fromRaw(raw: String?): WithdrawalStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class EarnSummary(
    @DocumentId val id: String = "",
    val userId: String = "",
    val availablePaise: Long = 0L,
    val pendingPaise: Long = 0L,
    val withdrawnPaise: Long = 0L,
    val currency: String = "INR",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class EarnLedgerEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val surveyId: String = "",
    val providerName: String = "",
    val grossPaise: Long = 0L,
    val userSharePaise: Long = 0L,
    val platformFeePaise: Long = 0L,
    val userSharePercent: Int = 90,
    val status: String = EarnTransactionStatus.PENDING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class WithdrawalRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val withdrawalId: String = "",
    val method: String = PayoutMethod.UPI.name,
    val maskedDestination: String = "",
    val amountPaise: Long = 0L,
    val providerFeePaise: Long = 0L,
    val netPayoutPaise: Long = 0L,
    val status: String = WithdrawalStatus.PENDING.name,
    val transactionRef: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)
