package com.example.ui.premium

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.PaymentReceipt
import com.example.model.PaymentVerificationStatus
import com.example.model.RefundStatus
import com.example.model.SubscriptionStatus
import com.example.model.UsageQuota
import com.example.payment.CreatePaymentOrderResponse
import com.example.payment.InstalledUpiApp
import com.example.payment.PaymentFlowState
import com.example.payment.PremiumScreenUiState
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
fun PremiumScreen(
    uiState: PremiumScreenUiState,
    usageQuota: UsageQuota = UsageQuota(),
    onUnlockPremiumClicked: () -> Unit,
    onConsentChanged: (Boolean) -> Unit,
    onBuildAuthorizedGatewayIntent: (CreatePaymentOrderResponse, InstalledUpiApp?) -> Intent?,
    onGatewayActivityResult: (Int, Intent?) -> Unit,
    onRecheckOrderStatus: (String) -> Unit,
    onResetFlowState: () -> Unit,
) {
    var launchError by remember { mutableStateOf<String?>(null) }

    val gatewayLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        onResult = { result ->
            onGatewayActivityResult(result.resultCode, result.data)
        },
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(RoyalMidnight, RoyalAbyss, RoyalMidnight))),
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .align(Alignment.Center)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Premium Hero Card
            Card(
                colors = CardDefaults.cardColors(containerColor = RoyalSapphireSurface),
                border = BorderStroke(1.5.dp, ChampagneGold.copy(alpha = 0.75f)),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(132.dp),
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_aetheron_banner_1796827686417),
                            contentDescription = "Aetheron AI Premium Banner",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(id = R.string.premium_title),
                                style = MaterialTheme.typography.headlineMedium,
                                color = ChampagneGold,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = stringResource(id = R.string.premium_price_label),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                if (uiState.entitlement.active) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(VerifiedEmerald.copy(alpha = 0.2f))
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                    ) {
                                        Icon(
                                            Icons.Filled.Verified,
                                            contentDescription = null,
                                            tint = VerifiedEmerald,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = "VERIFIED ACTIVE",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = VerifiedEmerald,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val billingText = uiState.entitlement.billingPeriodLabel.ifBlank {
                            "Billing period: Confirmed by verified payment gateway before checkout (never guessed or pre-charged)."
                        }
                        Text(
                            text = billingText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = ElectricAzure,
                        )

                        Text(
                            text = "• Priority Gemini streaming, extended 17-language voice & wake commands\n" +
                                "• Server-verified ₹19 checkout through authorized payment gateway & eligible UPI apps\n" +
                                "• Verified payee name is shown by the payment provider prior to authorization",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )

                        if (uiState.entitlement.active) {
                            val subStatus = SubscriptionStatus.fromRaw(uiState.entitlement.subscriptionStatus)
                            Card(
                                colors = CardDefaults.cardColors(containerColor = DeepSapphireContainer),
                                border = BorderStroke(1.dp, VerifiedEmerald.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "Subscription Status: ${subStatus.name}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = VerifiedEmerald,
                                    )
                                    if (uiState.entitlement.cancellationInfo.isNotBlank()) {
                                        Text(
                                            text = uiState.entitlement.cancellationInfo,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Checkbox(
                                    checked = uiState.recurringConsentChecked,
                                    onCheckedChange = onConsentChanged,
                                    colors = CheckboxDefaults.colors(checkedColor = ChampagneGold),
                                    modifier = Modifier.testTag("recurring_consent_checkbox"),
                                )
                                Text(
                                    text = "I acknowledge the ₹19 price and consent to recurring billing only if the verified gateway plan specifies a recurring period.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            Button(
                                onClick = {
                                    launchError = null
                                    onUnlockPremiumClicked()
                                },
                                enabled = uiState.flowState !is PaymentFlowState.CreatingOrder &&
                                    uiState.flowState !is PaymentFlowState.VerifyingServer,
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ChampagneGold,
                                    contentColor = RoyalMidnight,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("unlock_premium_button"),
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    text = stringResource(id = R.string.unlock_premium_button),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
            }

            // Plan Comparison Table & Account Image Allowance
            Card(
                colors = CardDefaults.cardColors(containerColor = RoyalSapphireSurface),
                border = BorderStroke(
                    1.dp,
                    if (uiState.entitlement.active) VerifiedEmerald.copy(alpha = 0.65f) else RoyalSapphireBorder,
                ),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("premium_usage_dashboard_card"),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val imgLimit = usageQuota.imageLimit.takeIf { it > 0 } ?: UsageQuota.DEFAULT_FREE_IMAGE_LIMIT
                    val imgUsed = usageQuota.imagesGenerated.coerceAtLeast(0)
                    val imgRemaining = (imgLimit - imgUsed).coerceAtLeast(0)

                    if (uiState.entitlement.active) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.Verified, contentDescription = null, tint = VerifiedEmerald)
                            Text(
                                text = "Premium Active",
                                style = MaterialTheme.typography.titleMedium,
                                color = VerifiedEmerald,
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Free vs Premium Plans",
                                style = MaterialTheme.typography.titleMedium,
                                color = ChampagneGold,
                            )
                            Text(
                                text = "Free Images: $imgRemaining/$imgLimit left",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (imgRemaining == 0) PendingAmber else ElectricAzure,
                                modifier = Modifier.testTag("premium_free_image_balance"),
                            )
                        }
                    }

                    HorizontalDivider(color = RoyalSapphireBorder.copy(alpha = 0.6f))

                    // Comparison Table Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Feature",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1.4f),
                        )
                        Text(
                            text = "Free",
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricAzure,
                            modifier = Modifier.weight(0.9f),
                        )
                        Text(
                            text = "Premium",
                            style = MaterialTheme.typography.labelLarge,
                            color = ChampagneGold,
                            modifier = Modifier.weight(0.9f),
                        )
                    }

                    ComparisonTableRow(feature = "AI questions", freeValue = "Unlimited", premiumValue = "Unlimited")
                    ComparisonTableRow(feature = "Voice questions", freeValue = "Unlimited", premiumValue = "Unlimited")
                    ComparisonTableRow(feature = "Image generation", freeValue = "10 total", premiumValue = "Unlimited*")
                    ComparisonTableRow(feature = "Speak Back", freeValue = "Available", premiumValue = "Available")
                    ComparisonTableRow(feature = "AI assistant", freeValue = "Available", premiumValue = "Available")

                    Text(
                        text = "*Subject to actual AI provider availability and applicable service limits.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (!uiState.entitlement.active) {
                        OutlinedButton(
                            onClick = {
                                launchError = null
                                onUnlockPremiumClicked()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("dashboard_upgrade_to_premium_button"),
                        ) {
                            Text("Upgrade to Premium (₹19)")
                        }
                    }
                }
            }

            if (!launchError.isNullOrBlank()) {
                StatusCard(
                    title = "Unable to Open Payment App",
                    message = launchError.orEmpty(),
                    accent = ErrorCrimson,
                )
            }

            // Active Payment Flow State Machine
            when (val flow = uiState.flowState) {
                is PaymentFlowState.Idle -> Unit

                is PaymentFlowState.GatewayNotConfigured -> {
                    StatusCard(
                        title = "Payment Gateway Verification Required",
                        message = flow.reason,
                        accent = PendingAmber,
                    )
                }

                is PaymentFlowState.CreatingOrder -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = RoyalSapphireElevated),
                        border = BorderStroke(1.dp, ChampagneGold),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = ChampagneGold)
                            Text(
                                text = "Creating server-validated ₹19 payment order...",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }

                is PaymentFlowState.MethodSelection -> {
                    MethodSelectionCard(
                        order = flow.order,
                        eligibleUpiApps = flow.eligibleUpiApps,
                        onSelectUpiApp = { app ->
                            val intent = onBuildAuthorizedGatewayIntent(flow.order, app)
                            if (intent != null) {
                                try {
                                    gatewayLauncher.launch(intent)
                                } catch (e: ActivityNotFoundException) {
                                    launchError = "Selected UPI app could not be opened."
                                }
                            }
                        },
                        onLaunchGatewayCheckout = {
                            val intent = onBuildAuthorizedGatewayIntent(flow.order, null)
                            if (intent != null) {
                                try {
                                    gatewayLauncher.launch(intent)
                                } catch (e: ActivityNotFoundException) {
                                    launchError = "No supported browser or UPI app found to authorize checkout."
                                }
                            }
                        },
                        onCancel = onResetFlowState,
                    )
                }

                is PaymentFlowState.AwaitingGatewayApp -> {
                    StatusCard(
                        title = "Authorizing via ${flow.methodLabel}",
                        message = "Complete authorization inside the payment provider. Verified payee: ${flow.order.verifiedPayeeName}.",
                        accent = ElectricAzure,
                    )
                }

                is PaymentFlowState.VerifyingServer -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = RoyalSapphireElevated),
                        border = BorderStroke(1.dp, ElectricAzure),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = ElectricAzure)
                            Text(
                                text = "Verifying gateway signature & webhook for order ${flow.orderId}...",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }

                is PaymentFlowState.VerifiedSuccess -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DeepSapphireContainer),
                        border = BorderStroke(1.5.dp, VerifiedEmerald),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("payment_verified_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = VerifiedEmerald)
                                Text(
                                    text = "Payment Verified — Premium Activated",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = VerifiedEmerald,
                                )
                            }
                            Text(
                                text = "Amount: ₹${flow.amountInr} • Payee: ${flow.verifiedPayeeName}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = "Transaction Ref: ${flow.transactionRef}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ChampagneGold,
                            )
                        }
                    }
                }

                is PaymentFlowState.PendingVerification -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = RoyalSapphireElevated),
                        border = BorderStroke(1.dp, PendingAmber),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Filled.HourglassTop, contentDescription = null, tint = PendingAmber)
                                Text(
                                    text = "Payment Pending Verification",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = PendingAmber,
                                )
                            }
                            Text(text = flow.message, style = MaterialTheme.typography.bodyMedium)
                            OutlinedButton(
                                onClick = { onRecheckOrderStatus(flow.orderId) },
                                modifier = Modifier.testTag("recheck_payment_status_button"),
                            ) {
                                Text("Check Server Status")
                            }
                        }
                    }
                }

                is PaymentFlowState.Cancelled -> {
                    StatusCard("Payment Cancelled", flow.message, PendingAmber)
                }

                is PaymentFlowState.Failed -> {
                    StatusCard("Payment Failed", flow.message, ErrorCrimson)
                }

                is PaymentFlowState.VerificationFailed -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = RoyalSapphireElevated),
                        border = BorderStroke(1.dp, ErrorCrimson),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Verification Failed",
                                style = MaterialTheme.typography.titleMedium,
                                color = ErrorCrimson,
                            )
                            Text(text = flow.message, style = MaterialTheme.typography.bodyMedium)
                            OutlinedButton(onClick = { onRecheckOrderStatus(flow.orderId) }) {
                                Text("Retry Server Verification")
                            }
                        }
                    }
                }

                is PaymentFlowState.DuplicateAttemptBlocked -> {
                    StatusCard(
                        title = "Duplicate Payment Blocked",
                        message = "${flow.message} (Order: ${flow.existingOrderId})",
                        accent = PendingAmber,
                    )
                }

                is PaymentFlowState.NetworkFailure -> {
                    StatusCard("Network Error", flow.message, ErrorCrimson)
                }
            }

            // Verified Receipts History
            if (uiState.receipts.isNotEmpty()) {
                Text(
                    text = "Verified Payment Receipts",
                    style = MaterialTheme.typography.titleMedium,
                    color = ChampagneGold,
                )
                uiState.receipts.forEach { receipt ->
                    ReceiptCard(receipt)
                }
            }

            // Security, Privacy & Refund Terms
            OutlinedCard(
                border = BorderStroke(1.dp, RoyalSapphireBorder),
                colors = CardDefaults.outlinedCardColors(containerColor = RoyalSapphireSurface.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Security, contentDescription = null, tint = ChampagneGold)
                        Text(
                            text = "Payment Security & Refund Terms",
                            style = MaterialTheme.typography.titleMedium,
                            color = ChampagneGold,
                        )
                    }
                    Text(
                        text = "• Aetheron AI never collects, asks for, or stores UPI PINs, OTPs, or banking passwords.\n" +
                            "• All orders, ₹19 amount checks, gateway signatures, and webhook activations run strictly over HTTPS on the backend server.\n" +
                            "• Refunds and cancellations follow your authorized payment gateway settlement policy and reflect automatically in your receipt status.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun MethodSelectionCard(
    order: CreatePaymentOrderResponse,
    eligibleUpiApps: List<InstalledUpiApp>,
    onSelectUpiApp: (InstalledUpiApp) -> Unit,
    onLaunchGatewayCheckout: () -> Unit,
    onCancel: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = RoyalSapphireElevated),
        border = BorderStroke(1.dp, ChampagneGold),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("payment_method_selection_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Verified Checkout Order",
                style = MaterialTheme.typography.titleMedium,
                color = ChampagneGold,
            )
            Text(
                text = "Verified Payee: ${order.verifiedPayeeName}\n" +
                    "Amount: ₹${order.amountInr} ${order.currency}\n" +
                    (if (order.billingPeriodLabel.isNotBlank()) "Billing Period: ${order.billingPeriodLabel}\n" else "") +
                    "Gateway: ${order.gatewayProvider} • Order: ${order.orderId}",
                style = MaterialTheme.typography.bodyMedium,
            )

            HorizontalDivider(color = RoyalSapphireBorder)

            if (eligibleUpiApps.isNotEmpty() && !order.upiIntentUri.isNullOrBlank()) {
                Text(
                    text = "Eligible UPI Apps on Device",
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricAzure,
                )
                eligibleUpiApps.forEach { app ->
                    OutlinedButton(
                        onClick = { onSelectUpiApp(app) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("upi_app_${app.packageName}"),
                    ) {
                        Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("Pay ₹${order.amountInr} via ${app.appLabel}")
                    }
                }
            }

            if (!order.checkoutUrl.isNullOrBlank() || order.supportedMethods.isNotEmpty()) {
                Button(
                    onClick = onLaunchGatewayCheckout,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("gateway_checkout_button"),
                ) {
                    Text("Continue to ${order.gatewayProvider} Checkout (₹${order.amountInr})")
                }
            }

            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Cancel Checkout")
            }
        }
    }
}

@Composable
private fun ReceiptCard(receipt: PaymentReceipt) {
    val status = PaymentVerificationStatus.fromRaw(receipt.status)
    val refund = RefundStatus.fromRaw(receipt.refundStatus)
    OutlinedCard(
        border = BorderStroke(1.dp, RoyalSapphireBorder),
        colors = CardDefaults.outlinedCardColors(containerColor = RoyalSapphireSurface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, tint = ChampagneGold, modifier = Modifier.size(18.dp))
                    Text(
                        text = "₹${receipt.amountInr} ${receipt.currency} • ${status.name}",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (status == PaymentVerificationStatus.VERIFIED) VerifiedEmerald else PendingAmber,
                    )
                }
                Text(
                    text = receipt.paymentMethod,
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricAzure,
                )
            }
            Text(
                text = "Payee: ${receipt.verifiedPayeeName}",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = "Ref: ${receipt.transactionRef.ifBlank { receipt.gatewayPaymentId }} • Order: ${receipt.orderId}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (refund != RefundStatus.NONE) {
                Text(
                    text = "Refund Status: ${refund.name}",
                    style = MaterialTheme.typography.labelMedium,
                    color = PendingAmber,
                )
            }
        }
    }
}

@Composable
private fun StatusCard(
    title: String,
    message: String,
    accent: androidx.compose.ui.graphics.Color,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = RoyalSapphireElevated),
        border = BorderStroke(1.dp, accent),
        shape = RoundedCornerShape(18.dp),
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
                Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = accent)
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = accent)
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun ComparisonTableRow(
    feature: String,
    freeValue: String,
    premiumValue: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = feature,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1.4f),
        )
        Text(
            text = freeValue,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.9f),
        )
        Text(
            text = premiumValue,
            style = MaterialTheme.typography.bodyMedium,
            color = VerifiedEmerald,
            modifier = Modifier.weight(0.9f),
        )
    }
}
