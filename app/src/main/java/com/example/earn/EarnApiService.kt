package com.example.earn

import com.example.BuildConfig
import com.example.payment.PaymentApiFactory
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

interface EarnApiService {
    @GET("v1/earn/surveys")
    suspend fun getAvailableSurveys(
        @Header("Authorization") bearerToken: String,
    ): Response<SurveysListResponse>

    @POST("v1/earn/surveys/{surveyId}/session")
    suspend fun startSurveySession(
        @Header("Authorization") bearerToken: String,
        @Path("surveyId") surveyId: String,
        @Body request: StartSurveySessionRequest,
    ): Response<StartSurveySessionResponse>

    @POST("v1/earn/withdrawals")
    suspend fun requestWithdrawal(
        @Header("Authorization") bearerToken: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body request: WithdrawalRequestPayload,
    ): Response<WithdrawalApiResponse>
}

object EarnApiFactory {
    fun createIfConfigured(baseUrl: String = BuildConfig.PAYMENT_BACKEND_BASE_URL): EarnApiService? {
        if (!PaymentApiFactory.isValidHttpsBackendUrl(baseUrl)) return null
        val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"

        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
            redactHeader("Authorization")
            redactHeader("Cookie")
        }

        val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()

        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()

        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(EarnApiService::class.java)
    }
}
