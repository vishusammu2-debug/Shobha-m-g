package com.example.data.repository

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

private const val TAG = "GeminiImageRepository"
private const val IMAGE_MODEL_NAME = "gemini-nano-banana-2.1"
private const val IMAGE_TIMEOUT_MS = 60_000L

class GeminiImageRepository {

    // Lazily initialized per Firebase AI Logic best practices; do NOT set ThinkingLevel.LOW on gemini-nano-banana-2.1.
    private val imageModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = IMAGE_MODEL_NAME,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            },
        )
    }

    suspend fun generateImage(
        prompt: String,
        sourceBitmap: Bitmap? = null,
    ): Bitmap {
        val cleanPrompt = prompt.trim()
        require(cleanPrompt.isNotEmpty()) { "Enter an image description first." }

        return try {
            withTimeout(IMAGE_TIMEOUT_MS) {
                val response = if (sourceBitmap != null) {
                    imageModel.generateContent(
                        content {
                            image(sourceBitmap)
                            text(cleanPrompt)
                        }
                    )
                } else {
                    imageModel.generateContent(cleanPrompt)
                }

                val generated = response.candidates
                    .firstOrNull()
                    ?.content
                    ?.parts
                    ?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()
                    ?.image

                generated ?: throw IllegalStateException(
                    "The AI provider did not return an image for this prompt. Try refining your description and retry."
                )
            }
        } catch (e: TimeoutCancellationException) {
            throw IllegalStateException(
                "Image generation timed out after 60 seconds. No image credit was deducted—tap Retry to try again.",
                e,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: QuotaExceededException) {
            Log.w(TAG, "Provider quota exceeded", e)
            throw IllegalStateException(
                "AI image provider quota or rate limit is temporarily reached. Please retry shortly. No image credit was deducted.",
                e,
            )
        } catch (e: RequestTimeoutException) {
            Log.w(TAG, "Request timeout", e)
            throw IllegalStateException(
                "AI image service timed out. Check your connection and retry. No image credit was deducted.",
                e,
            )
        } catch (e: ServerException) {
            Log.e(TAG, "Gemini image server error", e)
            val msg = e.message.orEmpty()
            val friendly = when {
                "billing" in msg.lowercase() || "blaze" in msg.lowercase() || "403" in msg ->
                    "Image generation requires active billing/permissions on the Firebase project (Blaze plan for $IMAGE_MODEL_NAME). (${msg.take(140)})"
                "app check" in msg.lowercase() ->
                    "App Check verification failed while contacting the image service. Ensure Firebase App Check is registered."
                "safety" in msg.lowercase() || "blocked" in msg.lowercase() ->
                    "The prompt or output was filtered by AI safety rules. Please adjust your prompt."
                else -> msg.ifBlank { "AI image service returned an error." }
            }
            throw IllegalStateException("$friendly No image credit was deducted.", e)
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected image generation failure", e)
            throw IllegalStateException(
                "${e.localizedMessage ?: "Unable to generate image right now."} No image credit was deducted.",
                e,
            )
        }
    }
}
