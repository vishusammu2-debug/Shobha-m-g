package com.example

import com.example.data.document.AttachmentKind
import com.example.data.document.DocumentAttachmentParser
import com.example.data.repository.UsageQuotaRepository
import com.example.earn.EarnAccountingCalculator
import com.example.model.LanguageOption
import com.example.model.PaymentReceipt
import com.example.model.PaymentVerificationStatus
import com.example.model.PremiumEntitlement
import com.example.model.RefundStatus
import com.example.model.SubscriptionStatus
import com.example.model.UsageQuota
import com.example.model.VoiceProfile
import com.example.payment.PREMIUM_PRICE_INR
import com.example.payment.PaymentApiFactory
import com.example.voice.AetheronTtsEngine
import com.example.voice.VoiceCommandIntent
import com.example.voice.VoiceCommandRouter
import com.example.voice.WakeWordController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AetheronUnitTest {

    @Test
    fun `all 17 languages including Kannada are available`() {
        assertEquals(17, LanguageOption.ALL_17.size)
        val kannada = LanguageOption.fromCode("kn-IN")
        assertEquals("Kannada", kannada.englishName)
        assertEquals("ಕನ್ನಡ", kannada.nativeName)
        assertTrue(kannada.greeting.isNotBlank())
    }

    @Test
    fun `at least 10 selectable voice profiles are configured`() {
        assertTrue(VoiceProfile.CURATED_VOICES.size >= 10)
        assertEquals(12, VoiceProfile.CURATED_VOICES.size)
        val uniqueIds = VoiceProfile.CURATED_VOICES.map { it.id }.toSet()
        assertEquals(VoiceProfile.CURATED_VOICES.size, uniqueIds.size)
    }

    @Test
    fun `Hey Aetheron wake phrase detection and command stripping work in English and Kannada`() {
        assertTrue(WakeWordController.containsWakePhrase("Hey Aetheron what is my schedule"))
        assertTrue(WakeWordController.containsWakePhrase("ಹೇ ಎಥೆರಾನ್ ಇಂದಿನ ಸುದ್ದಿ ಹೇಳಿ"))
        assertFalse(WakeWordController.containsWakePhrase("Turn on the bedroom lights"))
        assertEquals(
            "what is my schedule",
            WakeWordController.stripWakePhrase("Hey Aetheron, what is my schedule"),
        )
    }

    @Test
    fun `payment API rejects blank and non-HTTPS URLs and enforces Rs 19 price`() {
        assertEquals(19, PREMIUM_PRICE_INR)
        assertFalse(PaymentApiFactory.isValidHttpsBackendUrl(""))
        assertFalse(PaymentApiFactory.isValidHttpsBackendUrl("   "))
        assertFalse(PaymentApiFactory.isValidHttpsBackendUrl("http://payments.example.com"))
        assertTrue(PaymentApiFactory.isValidHttpsBackendUrl("https://payments.example.com"))
        assertNull(PaymentApiFactory.createIfConfigured(""))
        assertNull(PaymentApiFactory.createIfConfigured("http://payments.example.com"))
    }

    @Test
    fun `entitlement defaults to inactive and safe enum parsing prevents crashes`() {
        val defaultEntitlement = PremiumEntitlement()
        assertFalse(defaultEntitlement.active)
        assertEquals(19L, defaultEntitlement.amountInr)
        assertEquals(SubscriptionStatus.INACTIVE, SubscriptionStatus.fromRaw(defaultEntitlement.subscriptionStatus))
        assertEquals(SubscriptionStatus.INACTIVE, SubscriptionStatus.fromRaw("UNKNOWN_FUTURE_STATUS"))
        assertEquals(PaymentVerificationStatus.PENDING, PaymentVerificationStatus.fromRaw("UNRECOGNIZED"))
        assertEquals(RefundStatus.NONE, RefundStatus.fromRaw("UNRECOGNIZED"))
        val receipt = PaymentReceipt()
        assertEquals("INR", receipt.currency)
    }

    @Test
    fun `Free image quota enforces 10 generated images while questions remain unlimited and Premium is unlimited`() {
        val freshFree = UsageQuota(userId = "u1", imagesGenerated = 0, uploadsUsed = 0)
        val okCheck = UsageQuotaRepository.evaluateImageGenerationQuota(freshFree, isPremiumActive = false)
        assertTrue(okCheck.allowed)
        assertEquals(10, okCheck.imagesRemaining)

        // Mid usage (e.g. 9 generated -> 1 remaining)
        val nineUsed = UsageQuota(userId = "u1", imagesGenerated = 9, uploadsUsed = 0)
        val oneLeftCheck = UsageQuotaRepository.evaluateImageGenerationQuota(nineUsed, isPremiumActive = false)
        assertTrue(oneLeftCheck.allowed)
        assertEquals(1, oneLeftCheck.imagesRemaining)

        // At 10/10 generated -> blocked on Free with clear upgrade prompt
        val maxedImages = UsageQuota(userId = "u1", imagesGenerated = 10, uploadsUsed = 4)
        val blockedImg = UsageQuotaRepository.evaluateImageGenerationQuota(maxedImages, isPremiumActive = false)
        assertFalse(blockedImg.allowed)
        assertEquals(0, blockedImg.imagesRemaining)
        assertTrue(blockedImg.blockReason.orEmpty().contains("10/10"))

        // Even with 10 images generated, upload check passes when no files attached (AI questions never blocked)
        val uploadCheckNoFiles = UsageQuotaRepository.evaluateUploadQuota(maxedImages, isPremiumActive = false, requestedUploads = 0)
        assertTrue(uploadCheckNoFiles.allowed)

        // Free upload limit still respects 10 files
        val maxedUploads = UsageQuota(userId = "u1", imagesGenerated = 5, uploadsUsed = 10)
        val blockedUpload = UsageQuotaRepository.evaluateUploadQuota(maxedUploads, isPremiumActive = false, requestedUploads = 1)
        assertFalse(blockedUpload.allowed)
        assertTrue(blockedUpload.blockReason.orEmpty().contains("10/10"))

        // Premium active -> Unlimited* images & uploads
        val highUsagePremium = UsageQuota(userId = "u1", imagesGenerated = 140, uploadsUsed = 95)
        val premiumImageAllowed = UsageQuotaRepository.evaluateImageGenerationQuota(highUsagePremium, isPremiumActive = true)
        assertTrue(premiumImageAllowed.allowed)
        assertNull(premiumImageAllowed.imagesRemaining)

        val premiumUploadAllowed = UsageQuotaRepository.evaluateUploadQuota(highUsagePremium, isPremiumActive = true, requestedUploads = 4)
        assertTrue(premiumUploadAllowed.allowed)
        assertNull(premiumUploadAllowed.uploadsRemaining)
    }

    @Test
    fun `document validator accepts PDF DOCX TXT images and rejects unsafe or oversized files`() {
        val pdfOk = DocumentAttachmentParser.validateFileMetadata("algebra.pdf", "application/pdf", 1024L)
        assertTrue(pdfOk.valid)
        assertEquals(AttachmentKind.PDF, pdfOk.kind)

        val docxOk = DocumentAttachmentParser.validateFileMetadata(
            "notes.docx",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            2048L,
        )
        assertTrue(docxOk.valid)
        assertEquals(AttachmentKind.DOCX, docxOk.kind)

        val txtOk = DocumentAttachmentParser.validateFileMetadata("formulas.txt", "text/plain", 512L)
        assertTrue(txtOk.valid)
        assertEquals(AttachmentKind.TXT, txtOk.kind)

        val emptyFile = DocumentAttachmentParser.validateFileMetadata("empty.pdf", "application/pdf", 0L)
        assertFalse(emptyFile.valid)

        val hugeFile = DocumentAttachmentParser.validateFileMetadata(
            "huge.pdf",
            "application/pdf",
            DocumentAttachmentParser.MAX_FILE_BYTES + 1L,
        )
        assertFalse(hugeFile.valid)

        val legacyDoc = DocumentAttachmentParser.validateFileMetadata("old.doc", "application/msword", 5000L)
        assertFalse(legacyDoc.valid)

        val apkBlocked = DocumentAttachmentParser.validateFileMetadata("payload.apk", "application/vnd.android.package-archive", 5000L)
        assertFalse(apkBlocked.valid)
    }

    @Test
    fun `Aetheron Earn 90-10 and 95-5 BigDecimal distribution preserves exact paise sums`() {
        // Below ₹1,000 (50,000 paise) -> 90/10
        val baseSplit = EarnAccountingCalculator.calculateSplit(grossPaise = 10_000L, eligibleNetWithdrawablePaise = 50_000L)
        assertEquals(90, baseSplit.userSharePercent)
        assertEquals(10, baseSplit.platformFeePercent)
        assertEquals(9_000L, baseSplit.userSharePaise)
        assertEquals(1_000L, baseSplit.platformFeePaise)
        assertEquals(baseSplit.grossPaise, baseSplit.userSharePaise + baseSplit.platformFeePaise)

        // Odd amount HALF_UP check: 90% of 105 paise = 94.5 -> 95 user, 10 platform fee
        val oddSplit = EarnAccountingCalculator.calculateSplit(grossPaise = 105L, eligibleNetWithdrawablePaise = 99_999L)
        assertEquals(90, oddSplit.userSharePercent)
        assertEquals(95L, oddSplit.userSharePaise)
        assertEquals(10L, oddSplit.platformFeePaise)
        assertEquals(105L, oddSplit.userSharePaise + oddSplit.platformFeePaise)

        // At and above ₹1,000 (100,000 paise) -> 95/5
        val thresholdSplit = EarnAccountingCalculator.calculateSplit(grossPaise = 10_000L, eligibleNetWithdrawablePaise = 100_000L)
        assertEquals(95, thresholdSplit.userSharePercent)
        assertEquals(5, thresholdSplit.platformFeePercent)
        assertEquals(9_500L, thresholdSplit.userSharePaise)
        assertEquals(500L, thresholdSplit.platformFeePaise)
    }

    @Test
    fun `minimum Rs 200 withdrawal rules and destination validators enforce limits cleanly`() {
        val lowBalance = EarnAccountingCalculator.evaluateWithdrawalEligibility(
            availablePaise = 19_999L,
            requestedPaise = 19_999L,
        )
        assertFalse(lowBalance.eligible)

        val underMinRequest = EarnAccountingCalculator.evaluateWithdrawalEligibility(
            availablePaise = 30_000L,
            requestedPaise = 15_000L,
        )
        assertFalse(underMinRequest.eligible)

        val activeBlocked = EarnAccountingCalculator.evaluateWithdrawalEligibility(
            availablePaise = 50_000L,
            requestedPaise = 20_000L,
            hasActiveWithdrawal = true,
        )
        assertFalse(activeBlocked.eligible)

        val validWithdrawal = EarnAccountingCalculator.evaluateWithdrawalEligibility(
            availablePaise = 50_000L,
            requestedPaise = 25_000L,
            estimatedProviderFeePaise = 500L,
        )
        assertTrue(validWithdrawal.eligible)
        assertEquals(24_500L, validWithdrawal.estimatedNetPayoutPaise)

        assertTrue(EarnAccountingCalculator.isValidUpiId("user.name@okaxis"))
        assertFalse(EarnAccountingCalculator.isValidUpiId("not_a_upi_id"))
        assertTrue(EarnAccountingCalculator.isValidBankDetails("123456789012", "HDFC0001234", "Ananya Rao"))
        assertFalse(EarnAccountingCalculator.isValidBankDetails("12345", "INVALIDIFSC", "A"))
    }

    @Test
    fun `TTS chunk splitter breaks long replies into playable segments for pause-resume`() {
        val text = "Step 1: Factor the quadratic equation. Step 2: Set each factor equal to zero. " +
            "Step 3: Solve x - 2 = 0 and x - 3 = 0. Therefore x = 2 or x = 3."
        val chunks = AetheronTtsEngine.splitIntoSpeechChunks(text, maxChunkChars = 70)
        assertTrue(chunks.size >= 3)
        assertTrue(chunks.all { it.isNotBlank() && it.length <= 70 })
    }

    @Test
    fun `voice command router parses language switch, voice switch, battery check, app launch, and AI math query`() {
        val langCmd = VoiceCommandRouter.parseCommand("Switch language to Kannada")
        assertTrue(langCmd is VoiceCommandIntent.SwitchLanguage)
        assertEquals("kn-IN", (langCmd as VoiceCommandIntent.SwitchLanguage).language.code)

        val voiceCmd = VoiceCommandRouter.parseCommand("Change voice to Sovereign Sapphire")
        assertTrue(voiceCmd is VoiceCommandIntent.SwitchVoice)
        assertNotNull((voiceCmd as VoiceCommandIntent.SwitchVoice).voice)

        val batteryCmd = VoiceCommandRouter.parseCommand("Check battery level")
        assertTrue(batteryCmd is VoiceCommandIntent.ReadBatteryStatus)

        val openCmd = VoiceCommandRouter.parseCommand("Open Calculator")
        assertTrue(openCmd is VoiceCommandIntent.RequestOpenApp)
        assertEquals("Calculator", (openCmd as VoiceCommandIntent.RequestOpenApp).targetAppQuery)

        val mathQuery = VoiceCommandRouter.parseCommand("Solve 2x + 5 = 15 step by step")
        assertTrue(mathQuery is VoiceCommandIntent.AiQuery)
    }
}
