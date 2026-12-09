package com.example.ui.chat

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.document.AttachmentParseResult
import com.example.data.document.DocumentAttachmentParser
import com.example.data.document.ParsedAttachment
import com.example.data.repository.AetheronFirestoreRepository
import com.example.data.repository.AiStreamEvent
import com.example.data.repository.GeminiAiRepository
import com.example.data.repository.LocalServicePrefs
import com.example.data.repository.UsageQuotaRepository
import com.example.model.ChatMessage
import com.example.model.LanguageOption
import com.example.model.UsageQuota
import com.example.model.UserPreferences
import com.example.model.VoiceProfile
import com.example.voice.AetheronTtsEngine
import com.example.voice.AetheronWakeService
import com.example.voice.ListeningMode
import com.example.voice.PendingAppLaunchConfirmation
import com.example.voice.TtsPlaybackState
import com.example.voice.VoiceCommandIntent
import com.example.voice.VoiceCommandRouter
import com.example.voice.WakeWordController
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "AetheronViewModel"
private const val STOP_TIMEOUT_MS = 5000L

sealed interface StreamUiState {
    data object Idle : StreamUiState
    data object Loading : StreamUiState
    data class Streaming(val text: String) : StreamUiState
    data class Error(val message: String) : StreamUiState
}

sealed interface DataLoadState<out T> {
    data object Loading : DataLoadState<Nothing>
    data class Success<T>(val data: T) : DataLoadState<T>
    data class Error(val message: String) : DataLoadState<Nothing>
}

class AetheronViewModel(
    application: Application,
    private val currentUserId: String,
    private val firestoreRepository: AetheronFirestoreRepository,
    private val usageQuotaRepository: UsageQuotaRepository,
    private val geminiRepository: GeminiAiRepository,
    private val localServicePrefs: LocalServicePrefs,
    private val documentParser: DocumentAttachmentParser = DocumentAttachmentParser(application),
) : AndroidViewModel(application) {

    private fun appContext(): Context = getApplication<Application>().applicationContext
    private val ttsEngine = AetheronTtsEngine(application)

    private val _streamState = MutableStateFlow<StreamUiState>(StreamUiState.Idle)
    val streamState: StateFlow<StreamUiState> = _streamState.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _pendingAttachments = MutableStateFlow<List<ParsedAttachment>>(emptyList())
    val pendingAttachments: StateFlow<List<ParsedAttachment>> = _pendingAttachments.asStateFlow()

    private val _pendingAppLaunch = MutableStateFlow<PendingAppLaunchConfirmation?>(null)
    val pendingAppLaunch: StateFlow<PendingAppLaunchConfirmation?> = _pendingAppLaunch.asStateFlow()

    private val _quotaExceededPrompt = MutableStateFlow<String?>(null)
    val quotaExceededPrompt: StateFlow<String?> = _quotaExceededPrompt.asStateFlow()

    val isSpeaking: StateFlow<Boolean> = ttsEngine.isSpeaking
    val ttsPlaybackState: StateFlow<TtsPlaybackState> = ttsEngine.playbackState

    @Volatile
    private var latestIsPremiumActive: Boolean = false

    fun updatePremiumStatus(isActive: Boolean) {
        latestIsPremiumActive = isActive
        if (isActive) {
            _quotaExceededPrompt.value = null
        }
    }

    val usageQuotaState: StateFlow<UsageQuota> =
        usageQuotaRepository.observeUsageQuota(currentUserId)
            .catch { error ->
                Log.w(TAG, "Failed observing usage quota", error)
                emit(UsageQuota(userId = currentUserId))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UsageQuota(userId = currentUserId),
            )

    val preferencesState: StateFlow<DataLoadState<UserPreferences>> =
        firestoreRepository.observePreferences(currentUserId)
            .map<UserPreferences, DataLoadState<UserPreferences>> { prefs ->
                syncRuntimeSideEffects(prefs)
                DataLoadState.Success(prefs)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Failed observing preferences", root)
                emit(DataLoadState.Error(root.message ?: "Unable to sync settings."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = DataLoadState.Loading,
            )

    val chatHistoryState: StateFlow<DataLoadState<List<ChatMessage>>> =
        firestoreRepository.observeChatHistory(currentUserId)
            .map<List<ChatMessage>, DataLoadState<List<ChatMessage>>> { DataLoadState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Failed observing chat history", root)
                emit(DataLoadState.Error(root.message ?: "Unable to load chat history."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = DataLoadState.Loading,
            )

    private val wakeController = WakeWordController(
        context = application,
        onWakeDetected = {
            val prefs = currentPreferences()
            val language = LanguageOption.fromCode(prefs.languageCode)
            val voice = VoiceProfile.fromId(prefs.selectedVoiceId)
            ttsEngine.speak(
                text = "Yes, I am listening.",
                language = language,
                voiceProfile = voice,
                rateOverride = prefs.speechRate.toFloat(),
                pitchOverride = prefs.speechPitch.toFloat(),
            )
        },
        onCommandCaptured = { spokenText ->
            sendCommand(spokenText)
        },
        onErrorMessage = { msg ->
            _statusBanner.value = msg
        },
    )

    val listeningMode: StateFlow<ListeningMode> = wakeController.mode
    val partialTranscript: StateFlow<String> = wakeController.partialTranscript

    fun currentPreferences(): UserPreferences =
        (preferencesState.value as? DataLoadState.Success)?.data
            ?: UserPreferences(userId = currentUserId)

    private fun syncRuntimeSideEffects(prefs: UserPreferences) {
        viewModelScope.launch {
            localServicePrefs.update(
                wakePhraseEnabled = prefs.wakePhraseEnabled,
                floatingBubbleEnabled = prefs.floatingBubbleEnabled,
                languageCode = prefs.languageCode,
                selectedVoiceId = prefs.selectedVoiceId,
            )
        }
    }

    fun sendCommand(rawInput: String) {
        val prompt = rawInput.trim()
        if (prompt.isEmpty()) return
        if (_streamState.value is StreamUiState.Loading || _streamState.value is StreamUiState.Streaming) {
            return
        }

        when (val command = VoiceCommandRouter.parseCommand(prompt)) {
            is VoiceCommandIntent.SwitchLanguage -> {
                updateLanguage(command.language)
                val msg = "Language switched to ${command.language.englishName} (${command.language.nativeName})."
                _statusBanner.value = msg
                if (currentPreferences().autoSpeakEnabled) speakText(msg)
                return
            }
            is VoiceCommandIntent.SwitchVoice -> {
                updateVoice(command.voice)
                val msg = "Assistant voice changed to ${command.voice.displayName}."
                _statusBanner.value = msg
                if (currentPreferences().autoSpeakEnabled) speakText(msg)
                return
            }
            VoiceCommandIntent.ReadBatteryStatus -> {
                val diag = VoiceCommandRouter.readDeviceDiagnostics(appContext())
                val chargeLabel = if (diag.isCharging) "charging" else "not charging"
                val saverLabel = if (diag.powerSaveMode) "Battery Saver active" else "Battery Saver off"
                val msg = "Battery is at ${diag.batteryPercent}% ($chargeLabel, $saverLabel). Available RAM: ${diag.availableMemoryMb} MB of ${diag.totalMemoryMb} MB."
                _statusBanner.value = msg
                if (currentPreferences().autoSpeakEnabled) speakText(msg)
                return
            }
            is VoiceCommandIntent.RequestOpenApp -> {
                val matched = VoiceCommandRouter.findLaunchableApp(appContext(), command.targetAppQuery)
                if (matched != null) {
                    _pendingAppLaunch.value = matched
                } else {
                    _statusBanner.value = "Could not find an installed app matching \"${command.targetAppQuery}\"."
                }
                return
            }
            is VoiceCommandIntent.AiQuery -> {
                executeAiQuery(command.prompt)
            }
        }
    }

    private fun executeAiQuery(prompt: String) {
        val prefs = currentPreferences()
        val language = LanguageOption.fromCode(prefs.languageCode)
        val voice = VoiceProfile.fromId(prefs.selectedVoiceId)
        val attachments = _pendingAttachments.value
        val currentQuota = usageQuotaState.value

        // AI text and voice questions are unlimited for all Free & Premium users.
        // Only check file upload allowance when attachments are actually included.
        if (attachments.isNotEmpty()) {
            val uploadCheck = UsageQuotaRepository.evaluateUploadQuota(
                quota = currentQuota,
                isPremiumActive = latestIsPremiumActive,
                requestedUploads = attachments.size,
            )
            if (!uploadCheck.allowed) {
                _quotaExceededPrompt.value = uploadCheck.blockReason
                return
            }
        }

        _quotaExceededPrompt.value = null
        _pendingAttachments.value = emptyList()
        val requestId = UUID.randomUUID().toString()
        val history = (chatHistoryState.value as? DataLoadState.Success)?.data.orEmpty()
        val attachmentLabel = attachments.joinToString(", ") { it.displayName }.ifBlank { null }

        viewModelScope.launch {
            _streamState.value = StreamUiState.Loading
            _statusBanner.value = null

            val userSaveResult = firestoreRepository.addChatMessage(
                role = "user",
                text = prompt,
                languageCode = language.code,
                hasImageAttachment = attachments.isNotEmpty(),
                attachmentLabel = attachmentLabel,
            )
            userSaveResult.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Failed to save message to history."
            }

            try {
                var finalResponse = ""
                geminiRepository.streamReply(
                    prompt = prompt,
                    historyMessages = history,
                    language = language,
                    attachments = attachments,
                ).collect { event ->
                    when (event) {
                        is AiStreamEvent.Chunk -> {
                            _streamState.value = StreamUiState.Streaming(event.accumulatedText)
                        }
                        is AiStreamEvent.Completed -> {
                            finalResponse = event.finalText
                        }
                    }
                }

                if (finalResponse.isNotBlank()) {
                    firestoreRepository.addChatMessage(
                        role = "model",
                        text = finalResponse,
                        languageCode = language.code,
                        hasImageAttachment = false,
                    )
                    if (attachments.isNotEmpty()) {
                        usageQuotaRepository.recordSuccessfulUploadUsage(
                            userId = currentUserId,
                            requestId = requestId,
                            uploadCount = attachments.size,
                        ).onFailure { err ->
                            Log.w(TAG, "Upload usage sync warning", err)
                        }
                    }
                    _streamState.value = StreamUiState.Idle
                    if (prefs.autoSpeakEnabled) {
                        ttsEngine.speak(
                            text = finalResponse,
                            language = language,
                            voiceProfile = voice,
                            rateOverride = prefs.speechRate.toFloat(),
                            pitchOverride = prefs.speechPitch.toFloat(),
                        )
                    }
                } else {
                    _streamState.value = StreamUiState.Error(
                        "Aetheron AI returned an empty response. Please try again."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini timed out after fallback", e)
                _streamState.value = StreamUiState.Error(
                    "AI request timed out while waiting for Gemini. Please check your connection and try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini generation failed", e)
                _streamState.value = StreamUiState.Error(
                    e.localizedMessage ?: "AI service is temporarily unavailable or rate-limited. Please try again."
                )
            }
        }
    }

    fun confirmAppLaunch() {
        val pending = _pendingAppLaunch.value ?: return
        _pendingAppLaunch.value = null
        val launched = VoiceCommandRouter.launchConfirmedApp(appContext(), pending.packageName)
        if (!launched) {
            _statusBanner.value = "Unable to launch ${pending.appLabel}."
        }
    }

    fun dismissAppLaunch() {
        _pendingAppLaunch.value = null
    }

    fun dismissQuotaPrompt() {
        _quotaExceededPrompt.value = null
    }

    fun speakText(text: String) {
        val prefs = currentPreferences()
        val language = LanguageOption.fromCode(prefs.languageCode)
        val voice = VoiceProfile.fromId(prefs.selectedVoiceId)
        ttsEngine.speak(
            text = text,
            language = language,
            voiceProfile = voice,
            rateOverride = prefs.speechRate.toFloat(),
            pitchOverride = prefs.speechPitch.toFloat(),
        )
    }

    fun pauseSpeaking() {
        ttsEngine.pause()
    }

    fun resumeSpeaking() {
        ttsEngine.resume()
    }

    fun replayLastSpoken() {
        ttsEngine.replayLast()
    }

    fun previewVoice(voice: VoiceProfile) {
        val prefs = currentPreferences()
        val language = LanguageOption.fromCode(prefs.languageCode)
        ttsEngine.speak(
            text = language.greeting,
            language = language,
            voiceProfile = voice,
            rateOverride = voice.rate,
            pitchOverride = voice.pitch,
        )
    }

    fun stopSpeaking() {
        ttsEngine.stop()
    }

    fun startVoiceCommand() {
        val prefs = currentPreferences()
        ttsEngine.stop()
        wakeController.startSingleCommandCapture(prefs.languageCode)
    }

    fun stopVoiceListening() {
        wakeController.stopAll()
    }

    fun onLifecycleStopped() {
        // Battery optimization: stop single command capture & release mic if Wake Phrase is off
        if (!currentPreferences().wakePhraseEnabled) {
            wakeController.stopAll()
        }
    }

    fun syncWakeListenerWithPermission(hasRecordAudioPermission: Boolean) {
        val prefs = currentPreferences()
        if (prefs.wakePhraseEnabled && hasRecordAudioPermission) {
            wakeController.setWakeListening(true, prefs.languageCode)
        } else {
            wakeController.setWakeListening(false, prefs.languageCode)
        }
    }

    fun updateLanguage(language: LanguageOption) {
        val updated = currentPreferences().copy(languageCode = language.code)
        saveUpdatedPreferences(updated)
        if (updated.wakePhraseEnabled) {
            wakeController.setWakeListening(true, updated.languageCode)
        }
    }

    fun updateVoice(voice: VoiceProfile) {
        val updated = currentPreferences().copy(
            selectedVoiceId = voice.id,
            speechRate = voice.rate.toDouble(),
            speechPitch = voice.pitch.toDouble(),
        )
        saveUpdatedPreferences(updated)
    }

    fun updateSpeechRate(rate: Float) {
        val updated = currentPreferences().copy(speechRate = rate.toDouble().coerceIn(0.5, 2.0))
        saveUpdatedPreferences(updated)
    }

    fun updateSpeechPitch(pitch: Float) {
        val updated = currentPreferences().copy(speechPitch = pitch.toDouble().coerceIn(0.5, 2.0))
        saveUpdatedPreferences(updated)
    }

    fun setAutoSpeak(enabled: Boolean) {
        if (!enabled) ttsEngine.stop()
        saveUpdatedPreferences(currentPreferences().copy(autoSpeakEnabled = enabled))
    }

    fun setWakePhraseEnabled(enabled: Boolean, hasRecordAudioPermission: Boolean) {
        val prefs = currentPreferences()
        val effective = enabled && hasRecordAudioPermission
        saveUpdatedPreferences(prefs.copy(wakePhraseEnabled = effective))
        wakeController.setWakeListening(effective, prefs.languageCode)
        if (effective) {
            AetheronWakeService.start(appContext())
        } else {
            AetheronWakeService.stop(appContext())
        }
    }

    fun setFloatingBubbleEnabled(enabled: Boolean) {
        saveUpdatedPreferences(currentPreferences().copy(floatingBubbleEnabled = enabled))
    }

    fun launchSystemAssistantBubble() {
        AetheronWakeService.showSystemAssistantBubble(appContext())
    }

    private fun saveUpdatedPreferences(prefs: UserPreferences) {
        viewModelScope.launch {
            firestoreRepository.savePreferences(prefs).onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Failed to update settings."
            }
        }
    }

    fun attachFileUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val isPremium = latestIsPremiumActive
            val quota = usageQuotaState.value
            val maxAllowedInBatch = if (isPremium) {
                DocumentAttachmentParser.MAX_PREMIUM_FILES_PER_TURN
            } else {
                1
            }

            val currentQueue = _pendingAttachments.value.toMutableList()
            val rejectionMessages = mutableListOf<String>()

            for (uri in uris) {
                if (currentQueue.size >= maxAllowedInBatch) {
                    rejectionMessages.add(
                        if (isPremium) {
                            "Up to $maxAllowedInBatch files can be attached per message."
                        } else {
                            "Free plan allows 1 file per message. Upgrade to Premium for multi-file uploads."
                        }
                    )
                    break
                }

                val checkAfterAdd = UsageQuotaRepository.evaluateUploadQuota(
                    quota = quota,
                    isPremiumActive = isPremium,
                    requestedUploads = currentQueue.size + 1,
                )
                if (!checkAfterAdd.allowed) {
                    _quotaExceededPrompt.value = checkAfterAdd.blockReason
                    break
                }

                when (val result = documentParser.parseUri(uri)) {
                    is AttachmentParseResult.Success -> {
                        val totalBatchBytes = currentQueue.sumOf { it.sizeBytes } + result.attachment.sizeBytes
                        if (totalBatchBytes > DocumentAttachmentParser.MAX_TOTAL_BATCH_BYTES) {
                            rejectionMessages.add(
                                "Combined attachments exceed 40 MB per message (${result.attachment.displayName} skipped). No upload credit was used."
                            )
                        } else {
                            currentQueue.add(result.attachment)
                        }
                    }
                    is AttachmentParseResult.Rejected -> {
                        rejectionMessages.add(result.reason)
                    }
                }
            }

            _pendingAttachments.value = currentQueue
            if (rejectionMessages.isNotEmpty()) {
                _statusBanner.value = rejectionMessages.first()
            }
        }
    }

    fun removePendingAttachment(attachmentId: String) {
        _pendingAttachments.value = _pendingAttachments.value.filterNot { it.id == attachmentId }
    }

    fun clearPendingAttachments() {
        _pendingAttachments.value = emptyList()
    }

    fun clearChatHistory() {
        viewModelScope.launch {
            firestoreRepository.clearChatHistory()
                .onSuccess { _statusBanner.value = "Conversation history cleared." }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Could not clear history." }
        }
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    fun clearStreamError() {
        if (_streamState.value is StreamUiState.Error) {
            _streamState.value = StreamUiState.Idle
        }
    }

    override fun onCleared() {
        super.onCleared()
        ttsEngine.shutdown()
        wakeController.release()
    }
}
