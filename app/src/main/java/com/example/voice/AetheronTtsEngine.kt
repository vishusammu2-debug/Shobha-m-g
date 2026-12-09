package com.example.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.model.LanguageOption
import com.example.model.VoiceProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

private const val TAG = "AetheronTtsEngine"

enum class TtsPlaybackStatus {
    IDLE,
    SPEAKING,
    PAUSED,
}

data class TtsPlaybackState(
    val status: TtsPlaybackStatus = TtsPlaybackStatus.IDLE,
    val activeText: String? = null,
    val currentChunkIndex: Int = 0,
    val totalChunks: Int = 0,
) {
    val isSpeaking: Boolean get() = status == TtsPlaybackStatus.SPEAKING
    val isPaused: Boolean get() = status == TtsPlaybackStatus.PAUSED
    val canReplay: Boolean get() = !activeText.isNullOrBlank()
}

class AetheronTtsEngine(context: Context) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var isShutdown = false

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _playbackState = MutableStateFlow(TtsPlaybackState())
    val playbackState: StateFlow<TtsPlaybackState> = _playbackState.asStateFlow()

    private val _ttsReady = MutableStateFlow(false)
    val ttsReady: StateFlow<Boolean> = _ttsReady.asStateFlow()

    private var pendingUtterance: SpeechRequest? = null
    private var lastRequest: SpeechRequest? = null
    private var activeSessionId: String = ""
    private var activeChunks: List<String> = emptyList()
    private var activeChunkIdx: Int = 0

    private data class SpeechRequest(
        val text: String,
        val language: LanguageOption,
        val voiceProfile: VoiceProfile,
        val rateOverride: Float?,
        val pitchOverride: Float?,
    )

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (isShutdown) return@TextToSpeech
                if (status == TextToSpeech.SUCCESS) {
                    isInitialized = true
                    _ttsReady.value = true
                    attachListener()
                    pendingUtterance?.let { pending ->
                        pendingUtterance = null
                        speak(
                            text = pending.text,
                            language = pending.language,
                            voiceProfile = pending.voiceProfile,
                            rateOverride = pending.rateOverride,
                            pitchOverride = pending.pitchOverride,
                        )
                    }
                } else {
                    Log.w(TAG, "TextToSpeech init failed with status=$status")
                    _ttsReady.value = false
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to construct TextToSpeech", e)
        }
    }

    private fun attachListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                val parsed = parseUtteranceTag(utteranceId) ?: return
                if (parsed.first != activeSessionId) return
                activeChunkIdx = parsed.second
                _isSpeaking.value = true
                _playbackState.value = _playbackState.value.copy(
                    status = TtsPlaybackStatus.SPEAKING,
                    currentChunkIndex = activeChunkIdx,
                )
            }

            override fun onDone(utteranceId: String?) {
                val parsed = parseUtteranceTag(utteranceId) ?: return
                if (parsed.first != activeSessionId) return
                val doneIdx = parsed.second
                if (doneIdx >= activeChunks.lastIndex) {
                    _isSpeaking.value = false
                    _playbackState.value = _playbackState.value.copy(
                        status = TtsPlaybackStatus.IDLE,
                        currentChunkIndex = 0,
                    )
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                val parsed = parseUtteranceTag(utteranceId)
                if (parsed != null && parsed.first != activeSessionId) return
                _isSpeaking.value = false
                _playbackState.value = _playbackState.value.copy(status = TtsPlaybackStatus.IDLE)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                val parsed = parseUtteranceTag(utteranceId)
                if (parsed != null && parsed.first != activeSessionId) return
                Log.w(TAG, "TTS playback error code=$errorCode")
                _isSpeaking.value = false
                _playbackState.value = _playbackState.value.copy(status = TtsPlaybackStatus.IDLE)
            }
        })
    }

    fun speak(
        text: String,
        language: LanguageOption,
        voiceProfile: VoiceProfile,
        rateOverride: Float? = null,
        pitchOverride: Float? = null,
    ) {
        val cleanText = sanitizeForSpeech(text)
        if (cleanText.isBlank() || isShutdown) return

        val request = SpeechRequest(cleanText, language, voiceProfile, rateOverride, pitchOverride)
        lastRequest = request

        val engine = tts ?: return
        if (!isInitialized) {
            pendingUtterance = request
            return
        }

        val chunks = splitIntoSpeechChunks(cleanText)
        if (chunks.isEmpty()) return

        enqueueChunks(
            engine = engine,
            request = request,
            chunks = chunks,
            startIndex = 0,
        )
    }

    fun pause() {
        if (isShutdown || _playbackState.value.status != TtsPlaybackStatus.SPEAKING) return
        val resumeIndex = activeChunkIdx.coerceIn(0, (activeChunks.size - 1).coerceAtLeast(0))
        // Invalidate callbacks from the interrupted utterance session before stopping
        activeSessionId = ""
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error pausing TTS", e)
        }
        activeChunkIdx = resumeIndex
        _isSpeaking.value = false
        _playbackState.value = _playbackState.value.copy(
            status = TtsPlaybackStatus.PAUSED,
            currentChunkIndex = resumeIndex,
        )
    }

    fun resume() {
        if (isShutdown || !isInitialized) return
        val engine = tts ?: return
        val req = lastRequest ?: return
        if (activeChunks.isEmpty()) {
            speak(req.text, req.language, req.voiceProfile, req.rateOverride, req.pitchOverride)
            return
        }
        val startAt = activeChunkIdx.coerceIn(0, activeChunks.lastIndex)
        enqueueChunks(
            engine = engine,
            request = req,
            chunks = activeChunks,
            startIndex = startAt,
        )
    }

    fun replayLast() {
        val req = lastRequest ?: return
        speak(req.text, req.language, req.voiceProfile, req.rateOverride, req.pitchOverride)
    }

    private fun enqueueChunks(
        engine: TextToSpeech,
        request: SpeechRequest,
        chunks: List<String>,
        startIndex: Int,
    ) {
        try {
            val targetLocale = request.language.toLocale()
            val langResult = engine.setLanguage(targetLocale)
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.w(TAG, "Locale ${request.language.code} not fully installed on device TTS; falling back safely.")
            }

            selectMatchingSystemVoice(engine, request.language, request.voiceProfile)?.let { matchedVoice ->
                engine.voice = matchedVoice
            }

            val finalPitch = (request.pitchOverride ?: request.voiceProfile.pitch).coerceIn(0.5f, 2.0f)
            val finalRate = (request.rateOverride ?: request.voiceProfile.rate).coerceIn(0.5f, 2.0f)
            engine.setPitch(finalPitch)
            engine.setSpeechRate(finalRate)

            val newSessionId = UUID.randomUUID().toString().replace("-", "").take(12)
            activeSessionId = newSessionId
            activeChunks = chunks
            activeChunkIdx = startIndex

            _playbackState.value = TtsPlaybackState(
                status = TtsPlaybackStatus.SPEAKING,
                activeText = request.text,
                currentChunkIndex = startIndex,
                totalChunks = chunks.size,
            )
            _isSpeaking.value = true

            for (i in startIndex until chunks.size) {
                val queueMode = if (i == startIndex) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                engine.speak(chunks[i], queueMode, null, "aetheron_${newSessionId}_$i")
            }
        } catch (e: Exception) {
            Log.e(TAG, "TTS speak failed", e)
            _isSpeaking.value = false
            _playbackState.value = _playbackState.value.copy(status = TtsPlaybackStatus.IDLE)
        }
    }

    private fun selectMatchingSystemVoice(
        engine: TextToSpeech,
        language: LanguageOption,
        profile: VoiceProfile,
    ): Voice? {
        val availableVoices = try {
            engine.voices?.toList().orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
        if (availableVoices.isEmpty()) return null

        val langCodePrefix = language.code.substringBefore('-').lowercase()
        val localeMatches = availableVoices.filter { v ->
            v.locale?.language?.equals(langCodePrefix, ignoreCase = true) == true &&
                !v.isNetworkConnectionRequired
        }.ifEmpty {
            availableVoices.filter { v ->
                v.locale?.language?.equals(langCodePrefix, ignoreCase = true) == true
            }
        }
        if (localeMatches.isEmpty()) return null

        val profileIdx = VoiceProfile.CURATED_VOICES.indexOfFirst { it.id == profile.id }.coerceAtLeast(0)
        val filteredByHint = localeMatches.filter { voice ->
            val name = voice.name.lowercase()
            if (profile.preferFemaleHint) {
                name.contains("f") || name.contains("female") || name.contains("wavenet-a") || name.contains("wavenet-c")
            } else {
                name.contains("m") || name.contains("male") || name.contains("wavenet-b") || name.contains("wavenet-d")
            }
        }
        val pool = filteredByHint.ifEmpty { localeMatches }
        return pool[profileIdx % pool.size]
    }

    fun stop() {
        activeSessionId = ""
        activeChunks = emptyList()
        activeChunkIdx = 0
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping TTS", e)
        } finally {
            _isSpeaking.value = false
            _playbackState.value = _playbackState.value.copy(
                status = TtsPlaybackStatus.IDLE,
                currentChunkIndex = 0,
                totalChunks = 0,
            )
        }
    }

    fun shutdown() {
        isShutdown = true
        pendingUtterance = null
        activeSessionId = ""
        activeChunks = emptyList()
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            Log.w(TAG, "Error shutting down TTS", e)
        } finally {
            tts = null
            _isSpeaking.value = false
            _playbackState.value = TtsPlaybackState()
            _ttsReady.value = false
        }
    }

    companion object {
        private val SENTENCE_SPLIT_REGEX = Regex("(?<=[.!?।॥\\n])\\s+")

        fun sanitizeForSpeech(raw: String): String =
            raw.replace(Regex("[*#`~>]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()

        fun splitIntoSpeechChunks(cleanText: String, maxChunkChars: Int = 340): List<String> {
            val normalized = sanitizeForSpeech(cleanText)
            if (normalized.isBlank()) return emptyList()
            val rawSentences = normalized.split(SENTENCE_SPLIT_REGEX).filter { it.isNotBlank() }
            val result = mutableListOf<String>()
            val current = StringBuilder()

            for (sentence in rawSentences) {
                if (sentence.length > maxChunkChars) {
                    if (current.isNotEmpty()) {
                        result.add(current.toString().trim())
                        current.clear()
                    }
                    var start = 0
                    while (start < sentence.length) {
                        val end = (start + maxChunkChars).coerceAtMost(sentence.length)
                        result.add(sentence.substring(start, end).trim())
                        start = end
                    }
                } else if (current.length + sentence.length + 1 > maxChunkChars && current.isNotEmpty()) {
                    result.add(current.toString().trim())
                    current.clear()
                    current.append(sentence)
                } else {
                    if (current.isNotEmpty()) current.append(' ')
                    current.append(sentence)
                }
            }
            if (current.isNotEmpty()) {
                result.add(current.toString().trim())
            }
            return result
        }

        internal fun parseUtteranceTag(utteranceId: String?): Pair<String, Int>? {
            if (utteranceId.isNullOrBlank() || !utteranceId.startsWith("aetheron_")) return null
            val parts = utteranceId.removePrefix("aetheron_").split("_")
            if (parts.size != 2) return null
            val idx = parts[1].toIntOrNull() ?: return null
            return parts[0] to idx
        }
    }
}
