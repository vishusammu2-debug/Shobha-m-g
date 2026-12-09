package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "WakeWordController"

enum class ListeningMode {
    IDLE,
    WAKE_LISTENING,
    COMMAND_CAPTURING,
}

class WakeWordController(
    private val context: Context,
    private val onWakeDetected: () -> Unit,
    private val onCommandCaptured: (String) -> Unit,
    private val onErrorMessage: (String) -> Unit,
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var activeLanguageCode: String = "en-IN"
    private var wakeEnabled = false

    private val _mode = MutableStateFlow(ListeningMode.IDLE)
    val mode: StateFlow<ListeningMode> = _mode.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    fun isSpeechRecognitionAvailable(): Boolean =
        SpeechRecognizer.isRecognitionAvailable(appContext)

    fun startSingleCommandCapture(languageCode: String) {
        activeLanguageCode = languageCode
        mainHandler.post {
            if (!isSpeechRecognitionAvailable()) {
                onErrorMessage("Voice recognition service is unavailable on this device. You can type your command below.")
                _mode.value = ListeningMode.IDLE
                return@post
            }
            _mode.value = ListeningMode.COMMAND_CAPTURING
            _partialTranscript.value = ""
            startRecognitionInternal(isWakePass = false)
        }
    }

    fun setWakeListening(enabled: Boolean, languageCode: String) {
        wakeEnabled = enabled
        activeLanguageCode = languageCode
        mainHandler.post {
            if (!enabled) {
                if (_mode.value == ListeningMode.WAKE_LISTENING) {
                    stopInternal()
                }
                return@post
            }
            if (!isSpeechRecognitionAvailable()) {
                onErrorMessage("Speech recognition service unavailable for Hey Aetheron wake listener.")
                wakeEnabled = false
                _mode.value = ListeningMode.IDLE
                return@post
            }
            if (_mode.value == ListeningMode.IDLE) {
                _mode.value = ListeningMode.WAKE_LISTENING
                startRecognitionInternal(isWakePass = true)
            }
        }
    }

    fun stopAll() {
        wakeEnabled = false
        mainHandler.post { stopInternal() }
    }

    private fun stopInternal() {
        mainHandler.removeCallbacksAndMessages(null)
        try {
            recognizer?.stopListening()
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing SpeechRecognizer", e)
        } finally {
            recognizer = null
            _mode.value = ListeningMode.IDLE
            _partialTranscript.value = ""
        }
    }

    private fun startRecognitionInternal(isWakePass: Boolean) {
        try {
            recognizer?.destroy()
            val sr = SpeechRecognizer.createSpeechRecognizer(appContext)
            recognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit

                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val text = matches.firstOrNull().orEmpty()
                    if (isWakePass) {
                        if (containsWakePhrase(text)) {
                            _mode.value = ListeningMode.COMMAND_CAPTURING
                            onWakeDetected()
                        }
                    } else {
                        _partialTranscript.value = text
                    }
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val text = matches.firstOrNull().orEmpty().trim()
                    if (isWakePass) {
                        if (containsWakePhrase(text)) {
                            val trailingCommand = stripWakePhrase(text)
                            if (trailingCommand.isNotBlank()) {
                                _mode.value = ListeningMode.IDLE
                                onCommandCaptured(trailingCommand)
                            } else {
                                onWakeDetected()
                                _mode.value = ListeningMode.COMMAND_CAPTURING
                                startRecognitionInternal(isWakePass = false)
                                return
                            }
                        }
                        if (wakeEnabled) {
                            scheduleWakeRestart(delayMs = 350L)
                        } else {
                            _mode.value = ListeningMode.IDLE
                        }
                    } else {
                        _partialTranscript.value = ""
                        if (text.isNotBlank()) {
                            onCommandCaptured(text)
                        }
                        if (wakeEnabled) {
                            _mode.value = ListeningMode.WAKE_LISTENING
                            scheduleWakeRestart(delayMs = 600L)
                        } else {
                            _mode.value = ListeningMode.IDLE
                        }
                    }
                }

                override fun onError(error: Int) {
                    Log.d(TAG, "SpeechRecognizer error=$error (isWakePass=$isWakePass)")
                    if (isWakePass && wakeEnabled) {
                        val backoff = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1200L else 600L
                        scheduleWakeRestart(delayMs = backoff)
                    } else {
                        _partialTranscript.value = ""
                        if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                            onErrorMessage(mapRecognizerError(error))
                        }
                        if (wakeEnabled) {
                            _mode.value = ListeningMode.WAKE_LISTENING
                            scheduleWakeRestart(delayMs = 700L)
                        } else {
                            _mode.value = ListeningMode.IDLE
                        }
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, activeLanguageCode)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, activeLanguageCode)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            sr.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start speech recognizer", e)
            _mode.value = ListeningMode.IDLE
            onErrorMessage(e.localizedMessage ?: "Unable to start microphone listener.")
        }
    }

    private fun scheduleWakeRestart(delayMs: Long) {
        mainHandler.postDelayed({
            if (wakeEnabled && _mode.value != ListeningMode.COMMAND_CAPTURING) {
                _mode.value = ListeningMode.WAKE_LISTENING
                startRecognitionInternal(isWakePass = true)
            }
        }, delayMs)
    }

    fun release() {
        stopAll()
    }

    companion object {
        private val WAKE_PHRASES = listOf(
            "hey aetheron",
            "hey atheron",
            "aetheron",
            "ಹೇ ಎಥೆರಾನ್",
            "ಎಥೆರಾನ್",
        )

        fun containsWakePhrase(transcript: String): Boolean {
            val normalized = transcript.lowercase().trim()
            return WAKE_PHRASES.any { phrase -> normalized.contains(phrase) }
        }

        fun stripWakePhrase(transcript: String): String {
            var cleaned = transcript.trim()
            WAKE_PHRASES.forEach { phrase ->
                val idx = cleaned.lowercase().indexOf(phrase)
                if (idx >= 0) {
                    cleaned = cleaned.removeRange(idx, idx + phrase.length).trim()
                }
            }
            return cleaned.trimStart(',', '.', ':', ' ')
        }

        private fun mapRecognizerError(code: Int): String = when (code) {
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required for voice commands."
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network unavailable for voice recognition."
            SpeechRecognizer.ERROR_AUDIO -> "Microphone audio capture error."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice recognizer is busy; please try again."
            else -> "Could not recognize speech (code $code)."
        }
    }
}
