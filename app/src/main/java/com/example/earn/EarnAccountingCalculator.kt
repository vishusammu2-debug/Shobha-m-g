package com.example.earn

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

data class RevenueSplitResult(
    val grossPaise: Long,
    val userSharePaise: Long,
    val platformFeePaise: Long,
    val userSharePercent: Int,
    val platformFeePercent: Int,
)

data class WithdrawalEligibilityResult(
    val eligible: Boolean,
    val availablePaise: Long,
    val requestedPaise: Long,
    val estimatedProviderFeePaise: Long,
    val estimatedNetPayoutPaise: Long,
    val reason: String? = null,
)

object EarnAccountingCalculator {
    const val TIER_THRESHOLD_PAISE: Long = 100_000L // ₹1,000.00 net eligible withdrawable balance
    const val MIN_WITHDRAWAL_PAISE: Long = 20_000L   // ₹200.00 minimum withdrawal
    const val BASE_USER_PERCENT: Int = 90
    const val HIGH_TIER_USER_PERCENT: Int = 95

    private val UPI_REGEX = Regex("^[a-zA-Z0-9._\\-]{2,256}@[a-zA-Z0-9]{2,64}$")
    private val IFSC_REGEX = Regex("^[A-Z]{4}0[A-Z0-9]{6}$")
    private val ACCOUNT_REGEX = Regex("^\\d{9,18}$")

    fun resolveUserSharePercent(eligibleNetWithdrawablePaise: Long): Int =
        if (eligibleNetWithdrawablePaise >= TIER_THRESHOLD_PAISE) {
            HIGH_TIER_USER_PERCENT
        } else {
            BASE_USER_PERCENT
        }

    /**
     * Computes exact integer-paise distribution using BigDecimal HALF_UP rounding.
     * Guarantees `userSharePaise + platformFeePaise == grossPaise` with zero drift.
     * Applies only to newly confirmed rewards; past ledger entries are never modified retroactively.
     */
    fun calculateSplit(
        grossPaise: Long,
        eligibleNetWithdrawablePaise: Long,
    ): RevenueSplitResult {
        require(grossPaise >= 0L) { "Gross reward cannot be negative." }
        val userPercent = resolveUserSharePercent(eligibleNetWithdrawablePaise)
        val platformPercent = 100 - userPercent

        val grossBd = BigDecimal.valueOf(grossPaise)
        val userShare = grossBd
            .multiply(BigDecimal.valueOf(userPercent.toLong()))
            .divide(BigDecimal.valueOf(100L), 0, RoundingMode.HALF_UP)
            .toLong()
        val platformFee = grossPaise - userShare

        return RevenueSplitResult(
            grossPaise = grossPaise,
            userSharePaise = userShare,
            platformFeePaise = platformFee,
            userSharePercent = userPercent,
            platformFeePercent = platformPercent,
        )
    }

    fun evaluateWithdrawalEligibility(
        availablePaise: Long,
        requestedPaise: Long,
        estimatedProviderFeePaise: Long = 0L,
        hasActiveWithdrawal: Boolean = false,
    ): WithdrawalEligibilityResult {
        val safeFee = estimatedProviderFeePaise.coerceAtLeast(0L)
        if (hasActiveWithdrawal) {
            return WithdrawalEligibilityResult(
                eligible = false,
                availablePaise = availablePaise,
                requestedPaise = requestedPaise,
                estimatedProviderFeePaise = safeFee,
                estimatedNetPayoutPaise = (requestedPaise - safeFee).coerceAtLeast(0L),
                reason = "A withdrawal request is already pending or processing. Wait for settlement before creating another.",
            )
        }
        if (availablePaise < MIN_WITHDRAWAL_PAISE) {
            return WithdrawalEligibilityResult(
                eligible = false,
                availablePaise = availablePaise,
                requestedPaise = requestedPaise,
                estimatedProviderFeePaise = safeFee,
                estimatedNetPayoutPaise = (requestedPaise - safeFee).coerceAtLeast(0L),
                reason = "Minimum withdrawable balance is ${formatInr(MIN_WITHDRAWAL_PAISE)}. Current available balance: ${formatInr(availablePaise)}.",
            )
        }
        if (requestedPaise < MIN_WITHDRAWAL_PAISE) {
            return WithdrawalEligibilityResult(
                eligible = false,
                availablePaise = availablePaise,
                requestedPaise = requestedPaise,
                estimatedProviderFeePaise = safeFee,
                estimatedNetPayoutPaise = (requestedPaise - safeFee).coerceAtLeast(0L),
                reason = "Withdrawal amount must be at least ${formatInr(MIN_WITHDRAWAL_PAISE)}.",
            )
        }
        if (requestedPaise > availablePaise) {
            return WithdrawalEligibilityResult(
                eligible = false,
                availablePaise = availablePaise,
                requestedPaise = requestedPaise,
                estimatedProviderFeePaise = safeFee,
                estimatedNetPayoutPaise = (requestedPaise - safeFee).coerceAtLeast(0L),
                reason = "Requested amount exceeds available balance (${formatInr(availablePaise)}).",
            )
        }
        val netPayout = requestedPaise - safeFee
        if (netPayout <= 0L) {
            return WithdrawalEligibilityResult(
                eligible = false,
                availablePaise = availablePaise,
                requestedPaise = requestedPaise,
                estimatedProviderFeePaise = safeFee,
                estimatedNetPayoutPaise = 0L,
                reason = "Net payout after payment provider fee must be greater than ₹0.",
            )
        }
        return WithdrawalEligibilityResult(
            eligible = true,
            availablePaise = availablePaise,
            requestedPaise = requestedPaise,
            estimatedProviderFeePaise = safeFee,
            estimatedNetPayoutPaise = netPayout,
        )
    }

    fun isValidUpiId(upiId: String): Boolean = UPI_REGEX.matches(upiId.trim())

    fun isValidBankDetails(accountNumber: String, ifsc: String, holderName: String): Boolean =
        ACCOUNT_REGEX.matches(accountNumber.trim()) &&
            IFSC_REGEX.matches(ifsc.trim().uppercase(Locale.ROOT)) &&
            holderName.trim().length >= 2

    fun maskUpiId(upiId: String): String {
        val parts = upiId.trim().split("@")
        if (parts.size != 2) return "****"
        val user = parts[0]
        val maskedUser = if (user.length <= 3) "${user.first()}***" else "${user.take(2)}***${user.takeLast(2)}"
        return "$maskedUser@${parts[1]}"
    }

    fun maskBankAccount(accountNumber: String): String {
        val digits = accountNumber.trim()
        return if (digits.length <= 4) "****" else "XXXX-${digits.takeLast(4)}"
    }

    fun formatInr(paise: Long): String {
        val rupees = BigDecimal.valueOf(paise).divide(BigDecimal.valueOf(100L), 2, RoundingMode.HALF_UP)
        val indiaLocale = Locale.Builder().setLanguage("en").setRegion("IN").build()
        val formatter = NumberFormat.getCurrencyInstance(indiaLocale).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        return formatter.format(rupees)
    }
}
