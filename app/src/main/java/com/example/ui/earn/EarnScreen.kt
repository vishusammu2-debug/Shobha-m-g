package com.example.ui.earn

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.core.net.toUri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.earn.EarnAccountingCalculator
import com.example.earn.EarnScreenUiState
import com.example.earn.SurveyFeedState
import com.example.earn.SurveyOfferDto
import com.example.earn.WithdrawalActionState
import com.example.model.EarnLedgerEntry
import com.example.model.EarnTransactionStatus
import com.example.model.PayoutMethod
import com.example.model.WithdrawalRecord
import com.example.model.WithdrawalStatus
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.DeepSapphireContainer
import com.example.ui.theme.ElectricAzure
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.RoyalAbyss
import com.example.ui.theme.RoyalMidnight
import com.example.ui.theme.RoyalSapphireBorder
import com.example.ui.theme.RoyalSapphireElevated
import com.example.ui.theme.RoyalSapphireSurface
import com.example.ui.theme.VerifiedEmerald

@Composable
fun EarnScreen(
    uiState: EarnScreenUiState,
    onToggleConsent: (Boolean) -> Unit,
    onRefreshSurveys: () -> Unit,
    onStartSurvey: (String) -> Unit,
    onConsumeLaunchUrl: () -> Unit,
    onSubmitWithdrawal: (
        method: PayoutMethod,
        rupeesInput: String,
        upiId: String,
        accountNumber: String,
        ifsc: String,
        holderName: String,
    ) -> Unit,
    onResetWithdrawalState: () -> Unit,
    onDismissBanner: () -> Unit,
) {
    val context = LocalContext.current
    var showWithdrawForm by remember { mutableStateOf(false) }
    var selectedMethod by remember { mutableStateOf(PayoutMethod.UPI) }
    var amountInput by remember { mutableStateOf("200") }
    var upiInput by remember { mutableStateOf("") }
    var bankAccountInput by remember { mutableStateOf("") }
    var bankIfscInput by remember { mutableStateOf("") }
    var bankHolderInput by remember { mutableStateOf("") }

    LaunchedEffect(uiState.activeLaunchUrl) {
        val url = uiState.activeLaunchUrl
        if (!url.isNullOrBlank() && url.startsWith("https://")) {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
            } catch (_: Exception) {
                // Handled gracefully if no browser is installed
            } finally {
                onConsumeLaunchUrl()
            }
        }
    }

    val availablePaise = uiState.summary.availablePaise
    val activeSharePercent = EarnAccountingCalculator.resolveUserSharePercent(availablePaise)
    val platformSharePercent = 100 - activeSharePercent
    val progressToMin = (availablePaise.toFloat() / EarnAccountingCalculator.MIN_WITHDRAWAL_PAISE.toFloat())
        .coerceIn(0f, 1f)
    val hasActivePayout = uiState.withdrawals.any {
        val s = WithdrawalStatus.fromRaw(it.status)
        s == WithdrawalStatus.PENDING || s == WithdrawalStatus.PROCESSING
    }
    val canOpenWithdraw = availablePaise >= EarnAccountingCalculator.MIN_WITHDRAWAL_PAISE && !hasActivePayout

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(RoyalMidnight, RoyalAbyss, RoyalMidnight))),
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .align(Alignment.Center)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "AETHERON EARN",
                        style = MaterialTheme.typography.headlineMedium,
                        color = ChampagneGold,
                    )
                    Text(
                        text = "Verified Paid Surveys • Min ₹200 Withdrawal",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onRefreshSurveys,
                    modifier = Modifier.testTag("earn_refresh_button"),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh verified surveys", tint = ElectricAzure)
                }
            }

            if (!uiState.statusBanner.isNullOrBlank()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = RoyalSapphireElevated),
                    border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = uiState.statusBanner,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onDismissBanner) {
                            Icon(Icons.Filled.Close, contentDescription = "Dismiss banner")
                        }
                    }
                }
            }

            // Earnings Balance Dashboard & 90/10 vs 95/5 Distribution Tier
            Card(
                colors = CardDefaults.cardColors(containerColor = RoyalSapphireSurface),
                border = BorderStroke(1.5.dp, ChampagneGold.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "Withdrawable Balance",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = EarnAccountingCalculator.formatInr(availablePaise),
                                style = MaterialTheme.typography.headlineLarge,
                                color = ChampagneGold,
                                modifier = Modifier.testTag("earn_available_balance"),
                            )
                        }
                        Text(
                            text = "Tier: $activeSharePercent% You / $platformSharePercent% Fee",
                            style = MaterialTheme.typography.labelMedium,
                            color = RoyalMidnight,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (activeSharePercent == 95) VerifiedEmerald else ChampagneGold)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        BalancePill(
                            label = "Pending Review",
                            value = EarnAccountingCalculator.formatInr(uiState.summary.pendingPaise),
                            accent = PendingAmber,
                            modifier = Modifier.weight(1f),
                        )
                        BalancePill(
                            label = "Total Withdrawn",
                            value = EarnAccountingCalculator.formatInr(uiState.summary.withdrawnPaise),
                            accent = VerifiedEmerald,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (canOpenWithdraw) {
                                "Minimum ₹200.00 reached — eligible for UPI or Bank withdrawal."
                            } else if (hasActivePayout) {
                                "A withdrawal is currently pending/processing."
                            } else {
                                "Minimum withdrawal: ₹200.00 (${(progressToMin * 100).toInt()}% reached)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = ElectricAzure,
                        )
                        LinearProgressIndicator(
                            progress = { progressToMin },
                            color = if (canOpenWithdraw) VerifiedEmerald else ChampagneGold,
                            trackColor = RoyalMidnight,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                        )
                    }

                    Button(
                        onClick = { showWithdrawForm = !showWithdrawForm },
                        enabled = canOpenWithdraw,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ChampagneGold,
                            contentColor = RoyalMidnight,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_withdraw_button"),
                    ) {
                        Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(if (showWithdrawForm) "Hide Withdrawal Form" else "Withdraw Earnings (Min ₹200)")
                    }
                }
            }

            // Withdrawal Form (Min ₹200, UPI or Bank, NEVER asks for PIN or OTP)
            if (showWithdrawForm) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = RoyalSapphireElevated),
                    border = BorderStroke(1.dp, ChampagneGold),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Request Payout (Min ₹200)",
                            style = MaterialTheme.typography.titleMedium,
                            color = ChampagneGold,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilterChip(
                                selected = selectedMethod == PayoutMethod.UPI,
                                onClick = { selectedMethod = PayoutMethod.UPI },
                                label = { Text("UPI Payout") },
                                leadingIcon = { Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = DeepSapphireContainer,
                                    selectedLabelColor = ChampagneGold,
                                ),
                                modifier = Modifier.testTag("payout_method_upi"),
                            )
                            FilterChip(
                                selected = selectedMethod == PayoutMethod.BANK,
                                onClick = { selectedMethod = PayoutMethod.BANK },
                                label = { Text("Bank Account") },
                                leadingIcon = { Icon(Icons.Filled.AccountBalance, contentDescription = null) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = DeepSapphireContainer,
                                    selectedLabelColor = ChampagneGold,
                                ),
                                modifier = Modifier.testTag("payout_method_bank"),
                            )
                        }

                        OutlinedTextField(
                            value = amountInput,
                            onValueChange = { amountInput = it },
                            label = { Text("Amount in ₹ (min ₹200)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ChampagneGold,
                                unfocusedBorderColor = RoyalSapphireBorder,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("withdraw_amount_input"),
                        )

                        if (selectedMethod == PayoutMethod.UPI) {
                            OutlinedTextField(
                                value = upiInput,
                                onValueChange = { upiInput = it },
                                label = { Text("Destination UPI ID (e.g. name@bank)") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ChampagneGold,
                                    unfocusedBorderColor = RoyalSapphireBorder,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("withdraw_upi_input"),
                            )
                        } else {
                            OutlinedTextField(
                                value = bankHolderInput,
                                onValueChange = { bankHolderInput = it },
                                label = { Text("Account Holder / Guardian Name") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("withdraw_holder_input"),
                            )
                            OutlinedTextField(
                                value = bankAccountInput,
                                onValueChange = { bankAccountInput = it },
                                label = { Text("Bank Account Number") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("withdraw_account_input"),
                            )
                            OutlinedTextField(
                                value = bankIfscInput,
                                onValueChange = { bankIfscInput = it.uppercase() },
                                label = { Text("IFSC Code (11 chars)") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("withdraw_ifsc_input"),
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = VerifiedEmerald, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Security guarantee: Never share UPI PIN, OTP, or net-banking passwords. Payout provider fees (if any) are itemized before final transfer.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        when (val wState = uiState.withdrawalState) {
                            is WithdrawalActionState.Submitting -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = ChampagneGold)
                                    Text("Submitting idempotent payout request...")
                                }
                            }
                            is WithdrawalActionState.Submitted -> {
                                Text(
                                    text = "Withdrawal ${wState.record.status} (${EarnAccountingCalculator.formatInr(wState.record.netPayoutPaise)}) • Ref: ${wState.record.withdrawalId}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = VerifiedEmerald,
                                )
                            }
                            is WithdrawalActionState.Rejected -> {
                                Text(
                                    text = wState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ErrorCrimson,
                                )
                            }
                            WithdrawalActionState.Idle -> Unit
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    onResetWithdrawalState()
                                    onSubmitWithdrawal(
                                        selectedMethod,
                                        amountInput,
                                        upiInput,
                                        bankAccountInput,
                                        bankIfscInput,
                                        bankHolderInput,
                                    )
                                },
                                enabled = uiState.withdrawalState !is WithdrawalActionState.Submitting,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("submit_withdraw_button"),
                            ) {
                                Text("Confirm Withdrawal")
                            }
                            OutlinedButton(
                                onClick = {
                                    onResetWithdrawalState()
                                    showWithdrawForm = false
                                },
                                modifier = Modifier.height(48.dp),
                            ) {
                                Text("Close")
                            }
                        }
                    }
                }
            }

            // Revenue Split Rule & Compliance Disclosure
            OutlinedCard(
                border = BorderStroke(1.dp, RoyalSapphireBorder),
                colors = CardDefaults.outlinedCardColors(containerColor = RoyalSapphireSurface.copy(alpha = 0.85f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = ChampagneGold)
                        Text(
                            text = "Transparent 90/10 & 95/5 Revenue Split Rules",
                            style = MaterialTheme.typography.titleMedium,
                            color = ChampagneGold,
                        )
                    }
                    Text(
                        text = "• Below ₹1,000.00 verified net withdrawable balance: 90% user share / 10% platform fee.\n" +
                            "• ₹1,000.00 or higher verified net withdrawable balance: 95% user share / 5% platform fee.\n" +
                            "• Already confirmed survey credits are never altered retroactively when crossing ₹1,000.\n" +
                            "• Minor / Student Supervision Notice: KYC and bank/UPI payout accounts must belong to an eligible adult guardian where applicable.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Privacy Consent + Live Verified Surveys
            Card(
                colors = CardDefaults.cardColors(containerColor = RoyalSapphireSurface),
                border = BorderStroke(1.dp, RoyalSapphireBorder),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Authorized Survey Opportunities",
                        style = MaterialTheme.typography.titleMedium,
                        color = ChampagneGold,
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Checkbox(
                            checked = uiState.surveyConsentGranted,
                            onCheckedChange = onToggleConsent,
                            colors = CheckboxDefaults.colors(checkedColor = ChampagneGold),
                            modifier = Modifier.testTag("survey_consent_checkbox"),
                        )
                        Text(
                            text = "Privacy Consent: Allow Aetheron Earn to pass my anonymized account token & language preference solely to the authorized survey partner to qualify and credit verified surveys.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    HorizontalDivider(color = RoyalSapphireBorder.copy(alpha = 0.6f))

                    when (val feed = uiState.surveyFeedState) {
                        is SurveyFeedState.Loading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = ChampagneGold)
                                Text("Checking authorized survey provider...")
                            }
                        }
                        is SurveyFeedState.ConsentRequired -> {
                            InfoNotice(
                                icon = Icons.Filled.Info,
                                text = "Accept the privacy disclosure above to fetch verified paid surveys from our authorized partner.",
                                accent = ElectricAzure,
                            )
                        }
                        is SurveyFeedState.ProviderNotConfigured -> {
                            InfoNotice(
                                icon = Icons.Filled.ErrorOutline,
                                text = feed.message,
                                accent = PendingAmber,
                            )
                        }
                        is SurveyFeedState.Error -> {
                            InfoNotice(
                                icon = Icons.Filled.ErrorOutline,
                                text = feed.message,
                                accent = ErrorCrimson,
                            )
                        }
                        is SurveyFeedState.Loaded -> {
                            if (feed.providerDisclosure.isNotBlank()) {
                                Text(
                                    text = feed.providerDisclosure,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ElectricAzure,
                                )
                            }
                            if (feed.surveys.isEmpty()) {
                                Text(
                                    text = "No verified surveys match your profile right now. Check back shortly.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                feed.surveys.forEach { offer ->
                                    SurveyOfferCard(
                                        offer = offer,
                                        onStart = { onStartSurvey(offer.surveyId) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Reward Ledger History
            if (uiState.ledger.isNotEmpty()) {
                Text(
                    text = "Verified Reward Ledger",
                    style = MaterialTheme.typography.titleMedium,
                    color = ChampagneGold,
                )
                uiState.ledger.forEach { entry ->
                    LedgerEntryCard(entry)
                }
            }

            // Withdrawal History
            if (uiState.withdrawals.isNotEmpty()) {
                Text(
                    text = "Payout & Withdrawal History",
                    style = MaterialTheme.typography.titleMedium,
                    color = ChampagneGold,
                )
                uiState.withdrawals.forEach { wd ->
                    WithdrawalHistoryCard(wd)
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun BalancePill(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    OutlinedCard(
        border = BorderStroke(1.dp, RoyalSapphireBorder),
        colors = CardDefaults.outlinedCardColors(containerColor = DeepSapphireContainer),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text = value, style = MaterialTheme.typography.titleMedium, color = accent)
        }
    }
}

@Composable
private fun InfoNotice(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    accent: androidx.compose.ui.graphics.Color,
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        Text(text = text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun SurveyOfferCard(
    offer: SurveyOfferDto,
    onStart: () -> Unit,
) {
    OutlinedCard(
        border = BorderStroke(1.dp, RoyalSapphireBorder),
        colors = CardDefaults.outlinedCardColors(containerColor = DeepSapphireContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = offer.title, style = MaterialTheme.typography.titleMedium, color = ChampagneGold)
                Text(
                    text = "${offer.providerName} • ~${offer.estimatedMinutes} min • Your share (${offer.userSharePercent}%): ${EarnAccountingCalculator.formatInr(offer.estimatedUserSharePaise)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = onStart,
                modifier = Modifier.height(48.dp),
            ) {
                Text("Start")
                Spacer(Modifier.size(4.dp))
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun LedgerEntryCard(entry: EarnLedgerEntry) {
    val st = EarnTransactionStatus.fromRaw(entry.status)
    OutlinedCard(
        border = BorderStroke(1.dp, RoyalSapphireBorder),
        colors = CardDefaults.outlinedCardColors(containerColor = RoyalSapphireSurface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "${entry.providerName} (${entry.surveyId})",
                    style = MaterialTheme.typography.titleSmall,
                    color = ChampagneGold,
                )
                Text(
                    text = st.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (st == EarnTransactionStatus.APPROVED || st == EarnTransactionStatus.PAID) VerifiedEmerald else PendingAmber,
                )
            }
            Text(
                text = "Your Share (${entry.userSharePercent}%): ${EarnAccountingCalculator.formatInr(entry.userSharePaise)} • Platform Fee: ${EarnAccountingCalculator.formatInr(entry.platformFeePaise)} (Gross ${EarnAccountingCalculator.formatInr(entry.grossPaise)})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WithdrawalHistoryCard(record: WithdrawalRecord) {
    val st = WithdrawalStatus.fromRaw(record.status)
    OutlinedCard(
        border = BorderStroke(1.dp, RoyalSapphireBorder),
        colors = CardDefaults.outlinedCardColors(containerColor = RoyalSapphireSurface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = if (st == WithdrawalStatus.COMPLETED) VerifiedEmerald else PendingAmber, modifier = Modifier.size(16.dp))
                    Text(
                        text = "${EarnAccountingCalculator.formatInr(record.amountPaise)} via ${record.method}",
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                Text(
                    text = st.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (st == WithdrawalStatus.COMPLETED) VerifiedEmerald else PendingAmber,
                )
            }
            Text(
                text = "Destination: ${record.maskedDestination} • Net: ${EarnAccountingCalculator.formatInr(record.netPayoutPaise)} • Fee: ${EarnAccountingCalculator.formatInr(record.providerFeePaise)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (record.transactionRef.isNotBlank()) {
                Text(
                    text = "Ref: ${record.transactionRef}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricAzure,
                )
            }
        }
    }
}
