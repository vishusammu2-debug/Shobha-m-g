package com.example.data.repository

import android.util.Log
import com.example.data.document.AttachmentKind
import com.example.data.document.ParsedAttachment
import com.example.model.ChatMessage
import com.example.model.LanguageOption
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "GeminiAiRepository"
private const val PRIMARY_TIMEOUT_MS = 28_000L
private const val FALLBACK_TIMEOUT_MS = 40_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

sealed interface AiStreamEvent {
    data class Chunk(val accumulatedText: String) : AiStreamEvent
    data class Completed(val finalText: String) : AiStreamEvent
}

class GeminiAiRepository {

    private fun buildSystemInstruction(language: LanguageOption): Content = content {
        text(
            "You are Aetheron AI, a refined, accurate voice and academic problem-solving assistant. " +
                "Always respond clearly and naturally in ${language.englishName} " +
                "(${language.nativeName}, locale ${language.code}), unless the user explicitly requests translation. " +
                "Problem-solving rules: " +
                "1. Solve mathematics problems step by step, showing equations cleanly and double-checking arithmetic before stating the final result; never guess or claim an unverified calculation is verified. " +
                "2. Explain science, academic, and general knowledge questions accurately in simple, clear language. " +
                "3. When uploaded documents (PDF pages, DOCX, TXT) or images are provided, ground answers strictly in the actual attached contents, diagrams, and equations—never fabricate document contents. " +
                "4. If a question or attached image/document is unclear or unreadable, politely ask a specific clarification question. " +
                "5. Keep formatting clean for spoken Text-to-Speech playback."
        )
    }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        language: LanguageOption,
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = buildSystemInstruction(language),
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back to gemini-3.5-flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun streamReply(
        prompt: String,
        historyMessages: List<ChatMessage>,
        language: LanguageOption,
        attachments: List<ParsedAttachment> = emptyList(),
    ): Flow<AiStreamEvent> = flow {
        val primary by lazy {
            createModel(
                modelName = "gemini-4-hydrogen",
                level = ThinkingLevel.LOW,
                language = language,
            )
        }
        val fallback by lazy {
            createModel(
                modelName = "gemini-3.5-flash-lite",
                level = ThinkingLevel.MINIMAL,
                language = language,
            )
        }

        val historyContent = historyMessages
            .takeLast(14)
            .filter { it.text.isNotBlank() }
            .map { msg ->
                val role = if (msg.role == "model") "model" else "user"
                content(role) { text(msg.text) }
            }

        val accumulated = StringBuilder()
        val finalText = runWithFallback(primary, fallback) { model ->
            accumulated.clear()
            val stream = if (attachments.isNotEmpty()) {
                val multimodalPrompt = buildMultimodalPrompt(prompt, attachments)
                if (historyContent.isNotEmpty()) {
                    val chat = model.startChat(history = historyContent)
                    chat.sendMessageStream(multimodalPrompt)
                } else {
                    model.generateContentStream(multimodalPrompt)
                }
            } else {
                val chat = model.startChat(history = historyContent)
                chat.sendMessageStream(prompt)
            }
            stream.collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    emit(AiStreamEvent.Chunk(accumulated.toString()))
                }
            }
            accumulated.toString()
        }

        if (finalText.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }
        emit(AiStreamEvent.Completed(finalText))
    }

    private fun buildMultimodalPrompt(
        userPrompt: String,
        attachments: List<ParsedAttachment>,
    ): Content = content {
        val textSections = StringBuilder()
        attachments.forEachIndexed { index, item ->
            textSections.append("[Attachment ${index + 1}: ${item.displayName} (${item.kind.label})]\n")
            if (item.kind == AttachmentKind.PDF && item.pageCount > item.images.size) {
                textSections.append("Note: Rendered first ${item.images.size} of ${item.pageCount} PDF pages below.\n")
            }
            item.images.forEach { bitmap ->
                image(bitmap)
            }
            if (!item.extractedText.isNullOrBlank()) {
                textSections.append(item.extractedText).append("\n\n")
            }
        }
        textSections.append("User Question / Instruction:\n").append(userPrompt)
        text(textSections.toString())
    }
}
