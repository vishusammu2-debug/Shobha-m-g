# AETHERON AI — Verified Payment Backend & Gateway Setup Specification

## 1. Pre-Activation Verification Gate (Mandatory)

- **Proposed UPI Payment Destination (Unverified)**: `9980536289-1@naviaxis`
- **Status**: Treat as unverified configuration until your supported payment gateway (e.g., Razorpay, Cashfree Payments, or PhonePe PG) completes KYC, bank-account / VPA settlement verification, and returns an authorized merchant profile (`verifiedPayeeName`).
- **Rule**: Never embed gateway API secrets, webhook secrets, or unverified raw UPI redirects in the Android APK.

## 2. Required HTTPS Backend Endpoints

Deploy your backend behind HTTPS (`PAYMENT_BACKEND_BASE_URL`, e.g., `https://payments.yourdomain.com/`) and verify the Firebase Auth ID token (`Authorization: Bearer <idToken>`) on every request.

### A. `POST /v1/payments/orders`

- **Headers**:
  - `Authorization: Bearer <firebaseIdToken>`
  - `Idempotency-Key: <uuid>`
- **Request Body**:
  ```json
  {
    "planId": "aetheron_premium_19",
    "idempotencyKey": "<uuid>",
    "recurringConsentGranted": false
  }
  ```
- **Server Rules**:
  1. Ignore any client-supplied amount; enforce `19` INR (`1900` paise) server-side.
  2. Check `idempotencyKey` and open orders for `uid` to prevent duplicate charges (return HTTP `409` with `duplicateOfOrderId` if an active attempt is already open).
  3. Create an order on your verified payment gateway using server-side gateway credentials.
  4. Persist an initial `PENDING` record in Firestore `/users/{uid}/paymentReceipts/{orderId}` via **Firebase Admin SDK**.
- **Response (`200 OK`)**:
  ```json
  {
    "orderId": "ord_internal_001",
    "gatewayOrderId": "order_gateway_xyz",
    "gatewayProvider": "Razorpay",
    "verifiedPayeeName": "Verified Merchant Legal Name",
    "amountInr": 19,
    "currency": "INR",
    "billingPeriodLabel": "One-time unlock (or configured billing cycle)",
    "recurringBilling": false,
    "supportedMethods": [
      { "code": "UPI_INTENT", "label": "UPI App" },
      { "code": "CARD", "label": "Cards & NetBanking" }
    ],
    "upiIntentUri": "upi://pay?...",
    "checkoutUrl": "https://checkout.gateway.example/..."
  }
  ```

### B. `POST /v1/payments/verify` & Gateway Webhook

- **Request Body**:
  ```json
  {
    "orderId": "ord_internal_001",
    "gatewayOrderId": "order_gateway_xyz",
    "gatewayPaymentId": "pay_123",
    "gatewaySignature": "<hmac_sha256>",
    "upiTxnRef": "<upi_rrn>",
    "clientResultStatus": "SUBMITTED"
  }
  ```
- **Server Rules**:
  1. Verify HMAC-SHA256 `gatewaySignature` and cross-check payment amount (`1900` paise, `INR`) and status (`captured`) directly with the gateway API and signed webhook.
  2. Only after signature + server status verification succeed, write via **Firebase Admin SDK**:
     - `/users/{uid}/paymentReceipts/{orderId}` (`status: "VERIFIED"`, `transactionRef`, `verifiedPayeeName`, `refundStatus: "NONE"`)
     - `/users/{uid}/premiumEntitlement/status` (`active: true`, `planId: "aetheron_premium_19"`, `amountInr: 19`, `subscriptionStatus: "ACTIVE"`, `latestReceiptId: orderId`, `verifiedAt: FieldValue.serverTimestamp()`)
  3. Update refund events (`REQUESTED`, `PROCESSED`, `FAILED`) from gateway refund webhooks directly into the receipt and entitlement documents.

### C. `GET /v1/payments/orders/{orderId}`

- Returns authoritative status (`VERIFIED`, `PENDING`, `FAILED`, `CANCELLED`, `REFUNDED`) and `refundStatus` for the authenticated `uid`.

## 3. AETHERON EARN & USAGE QUOTA ENDPOINTS

### D. `GET /v1/earn/surveys` & `POST /v1/earn/surveys/{surveyId}/session`

- Integrate an authorized survey partner SDK/API using server-side partner credentials (never embed survey secret keys in Android).
- Enforce explicit user consent (`consentGranted == true`) before initiating external sessions.
- On verified survey completion webhooks from the survey provider, use `BigDecimal` (`RoundingMode.HALF_UP`) to compute exact user share:
  - `90% user / 10% platform fee` when current net withdrawable balance `< 100000` paise (`₹1,000.00`).
  - `95% user / 5% platform fee` when current net withdrawable balance `>= 100000` paise (`₹1,000.00`).
- Never modify previously confirmed `earnLedger` entries retroactively when a user reaches `₹1,000.00`.

### E. `POST /v1/earn/withdrawals`

- Enforce minimum withdrawal `>= 20000` paise (`₹200.00`), check available balance server-side, prevent concurrent/duplicate requests via `Idempotency-Key`, itemize payment provider fees, and write status updates into `/users/{uid}/withdrawals/{withdrawalId}` and `/users/{uid}/earnSummary/balance` via Firebase Admin SDK.

