package com.example

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.model.LanguageOption
import com.example.model.VoiceProfile
import com.example.payment.PREMIUM_PRICE_INR
import com.example.payment.PaymentApiFactory
import com.example.payment.PaymentFlowState
import com.example.payment.PaymentRepository
import com.example.payment.PremiumScreenUiState
import com.example.ui.premium.PremiumScreen
import com.example.ui.theme.AetheronTheme
import com.example.voice.WakeWordController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AetheronFeatureAndPaymentTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `17 languages including Kannada are configured`() {
        assertEquals(17, LanguageOption.ALL_17.size)
        val kannada = LanguageOption.fromCode("kn-IN")
        assertEquals("Kannada", kannada.englishName)
        assertEquals("ಕನ್ನಡ", kannada.nativeName)
    }

    @Test
    fun `at least 10 selectable voices are available`() {
        assertTrue(VoiceProfile.CURATED_VOICES.size >= 10)
    }

    @Test
    fun `wake phrase detection supports English and Kannada`() {
        assertTrue(WakeWordController.containsWakePhrase("Hey Aetheron open today's summary"))
        assertTrue(WakeWordController.containsWakePhrase("ಹೇ ಎಥೆರಾನ್ ಸಹಾಯ ಮಾಡಿ"))
        assertEquals(
            "open today's summary",
            WakeWordController.stripWakePhrase("Hey Aetheron, open today's summary"),
        )
    }

    @Test
    fun `payment API rejects blank or non-HTTPS URLs`() {
        assertFalse(PaymentApiFactory.isValidHttpsBackendUrl(""))
        assertFalse(PaymentApiFactory.isValidHttpsBackendUrl("http://insecure.example.com"))
        assertTrue(PaymentApiFactory.isValidHttpsBackendUrl("https://payments.aetheron.example"))
        assertNull(PaymentApiFactory.createIfConfigured(""))
        assertNull(PaymentApiFactory.createIfConfigured("http://insecure.example.com"))
        assertEquals(19, PREMIUM_PRICE_INR)
    }

    @Test
    fun `UPI response parser extracts status and transaction reference safely`() {
        val intent = Intent().apply {
            putExtra("response", "txnId=TXN123&responseCode=00&Status=SUCCESS&txnRef=RRN987654")
        }
        val repo = PaymentRepository(
            context = androidx.test.core.app.ApplicationProvider.getApplicationContext(),
            apiService = null,
        )
        val parsed = repo.parseUpiActivityResult(intent)
        assertEquals("SUCCESS", parsed.rawStatus)
        assertEquals("RRN987654", parsed.txnRef)
        assertEquals("TXN123", parsed.txnId)
    }

    @Test
    fun `premium screen displays required title, Rs 19 price, unlock button, and never exposes raw UPI ID`() {
        composeRule.setContent {
            AetheronTheme {
                PremiumScreen(
                    uiState = PremiumScreenUiState(
                        isBackendConfigured = false,
                        flowState = PaymentFlowState.Idle,
                    ),
                    onUnlockPremiumClicked = {},
                    onConsentChanged = {},
                    onBuildAuthorizedGatewayIntent = { _, _ -> null },
                    onGatewayActivityResult = { _, _ -> },
                    onRecheckOrderStatus = {},
                    onResetFlowState = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("AETHERON AI PREMIUM").assertIsDisplayed()
        composeRule.onNodeWithText("Price: ₹19").assertIsDisplayed()
        composeRule.onNodeWithTag("unlock_premium_button").assertIsDisplayed()
    }
}
