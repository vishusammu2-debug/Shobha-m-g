package com.example.earn

import com.example.BuildConfig
import com.example.payment.PaymentApiFactory
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.IOException

sealed interface FetchSurveysResult {
    data object NotConfigured : FetchSurveysResult
    data class Success(val response: SurveysListResponse) : FetchSurveysResult
    data class Error(val message: String) : FetchSurveysResult
}

sealed interface StartSurveyResult {
    data class Success(val session: StartSurveySessionResponse) : StartSurveyResult
    data class Error(val message: String) : StartSurveyResult
}

sealed interface SubmitWithdrawalResult {
    data class Success(val response: WithdrawalApiResponse) : SubmitWithdrawalResult
    data class Error(val message: String) : SubmitWithdrawalResult
}

class EarnRepository(
    private val auth: FirebaseAuth = Firebase.auth,
    private val earnApi: EarnApiService? = EarnApiFactory.createIfConfigured(),
) {
    fun isBackendConfigured(): Boolean =
        earnApi != null && PaymentApiFactory.isValidHttpsBackendUrl(BuildConfig.PAYMENT_BACKEND_BASE_URL)

    private suspend fun fetchFirebaseIdToken(): String {
        val user = auth.currentUser
            ?: throw IllegalStateException("Google Sign-In required before accessing Aetheron Earn.")
        return user.getIdToken(false).await().token
            ?: throw IllegalStateException("Unable to acquire Firebase auth token.")
    }

    suspend fun fetchAvailableSurveys(): FetchSurveysResult = withContext(Dispatchers.IO) {
        val api = earnApi
        if (api == null) {
            return@withContext FetchSurveysResult.NotConfigured
        }
        return@withContext try {
            val token = fetchFirebaseIdToken()
            val resp = api.getAvailableSurveys("Bearer $token")
            if (resp.isSuccessful && resp.body() != null) {
                val body = resp.body()!!
                if (!body.configured) {
                    FetchSurveysResult.NotConfigured
                } else {
                    FetchSurveysResult.Success(body)
                }
            } else if (resp.code() == 501 || resp.code() == 503) {
                FetchSurveysResult.NotConfigured
            } else {
                FetchSurveysResult.Error("Survey provider returned HTTP ${resp.code()}. Please try again later.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            FetchSurveysResult.Error("Network unavailable while loading verified surveys.")
        } catch (e: Exception) {
            FetchSurveysResult.Error(e.localizedMessage ?: "Unable to fetch surveys right now.")
        }
    }

    suspend fun startSurveySession(
        surveyId: String,
        consentGranted: Boolean,
        locale: String,
    ): StartSurveyResult = withContext(Dispatchers.IO) {
        if (!consentGranted) {
            return@withContext StartSurveyResult.Error(
                "Please review and accept the Survey Privacy & Data Sharing consent before opening a survey."
            )
        }
        val api = earnApi ?: return@withContext StartSurveyResult.Error(
            "Authorized survey provider backend is not configured yet."
        )
        return@withContext try {
            val token = fetchFirebaseIdToken()
            val resp = api.startSurveySession(
                bearerToken = "Bearer $token",
                surveyId = surveyId,
                request = StartSurveySessionRequest(consentGranted = true, locale = locale),
            )
            val body = resp.body()
            if (resp.isSuccessful && body != null && body.surveyLaunchUrl.startsWith("https://")) {
                StartSurveyResult.Success(body)
            } else {
                StartSurveyResult.Error("Unable to start survey session (HTTP ${resp.code()}).")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            StartSurveyResult.Error("Network error starting survey session.")
        } catch (e: Exception) {
            StartSurveyResult.Error(e.localizedMessage ?: "Failed to start survey session.")
        }
    }

    suspend fun requestWithdrawal(payload: WithdrawalRequestPayload): SubmitWithdrawalResult =
        withContext(Dispatchers.IO) {
            val api = earnApi ?: return@withContext SubmitWithdrawalResult.Error(
                "Authorized payout backend is not configured yet. No withdrawal request was sent."
            )
            return@withContext try {
                val token = fetchFirebaseIdToken()
                val resp = api.requestWithdrawal(
                    bearerToken = "Bearer $token",
                    idempotencyKey = payload.idempotencyKey,
                    request = payload,
                )
                val body = resp.body()
                if (resp.isSuccessful && body != null) {
                    SubmitWithdrawalResult.Success(body)
                } else if (resp.code() == 409) {
                    SubmitWithdrawalResult.Error("Duplicate withdrawal attempt blocked. Wait for your existing withdrawal to settle.")
                } else {
                    SubmitWithdrawalResult.Error("Payout request rejected by server (HTTP ${resp.code()}).")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                SubmitWithdrawalResult.Error("Network error while submitting withdrawal request.")
            } catch (e: Exception) {
                SubmitWithdrawalResult.Error(e.localizedMessage ?: "Unable to submit withdrawal request.")
            }
        }
}
