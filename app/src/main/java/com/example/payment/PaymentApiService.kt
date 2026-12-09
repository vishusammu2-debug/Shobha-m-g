package com.example.payment

import com.example.BuildConfig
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

interface PaymentApiService {
    @POST("v1/payments/orders")
    suspend fun createOrder(
        @Header("Authorization") bearerToken: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body request: CreatePaymentOrderRequest,
    ): Response<CreatePaymentOrderResponse>

    @POST("v1/payments/verify")
    suspend fun verifyPayment(
        @Header("Authorization") bearerToken: String,
        @Body request: VerifyPaymentRequest,
    ): Response<VerifyPaymentResponse>

    @GET("v1/payments/orders/{orderId}")
    suspend fun getOrderStatus(
        @Header("Authorization") bearerToken: String,
        @Path("orderId") orderId: String,
    ): Response<PaymentStatusResponse>
}

object PaymentApiFactory {
    fun isValidHttpsBackendUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        return trimmed.startsWith("https://", ignoreCase = true) && trimmed.length > 10
    }

    fun createIfConfigured(baseUrl: String = BuildConfig.PAYMENT_BACKEND_BASE_URL): PaymentApiService? {
        if (!isValidHttpsBackendUrl(baseUrl)) return null
        val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"

        val logging = HttpLoggingInterceptor().apply {
            // Never log Authorization headers or sensitive payment payloads
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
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
            .create(PaymentApiService::class.java)
    }
}
