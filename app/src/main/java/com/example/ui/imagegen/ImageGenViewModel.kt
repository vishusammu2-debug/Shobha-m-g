package com.example.ui.imagegen

import android.app.Application
import android.content.Intent
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.GeminiImageRepository
import com.example.data.repository.GeneratedImageStorage
import com.example.data.repository.ImageQuotaCheckResult
import com.example.data.repository.UsageQuotaRepository
import com.example.model.GeneratedImageItem
import com.example.model.UsageQuota
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "ImageGenViewModel"
private const val STOP_TIMEOUT_MS = 5000L

sealed interface ImageGenUiState {
    data object Idle : ImageGenUiState
    data class Generating(val prompt: String, val isRegeneration: Boolean) : ImageGenUiState
    data class Success(val item: GeneratedImageItem) : ImageGenUiState
    data class Error(val prompt: String, val message: String) : ImageGenUiState
}

class ImageGenViewModel(
    application: Application,
    private val currentUserId: String,
    private val usageQuotaRepository: UsageQuotaRepository,
    private val geminiImageRepository: GeminiImageRepository = GeminiImageRepository(),
    private val galleryStorage: GeneratedImageStorage = GeneratedImageStorage(application, currentUserId),
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow<ImageGenUiState>(ImageGenUiState.Idle)
    val uiState: StateFlow<ImageGenUiState> = _uiState.asStateFlow()

    private val _gallery = MutableStateFlow<List<GeneratedImageItem>>(emptyList())
    val gallery: StateFlow<List<GeneratedImageItem>> = _gallery.asStateFlow()

    private val _promptText = MutableStateFlow("")
    val promptText: StateFlow<String> = _promptText.asStateFlow()

    private val _editingSourceItem = MutableStateFlow<GeneratedImageItem?>(null)
    val editingSourceItem: StateFlow<GeneratedImageItem?> = _editingSourceItem.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _pendingShareIntent = MutableStateFlow<Intent?>(null)
    val pendingShareIntent: StateFlow<Intent?> = _pendingShareIntent.asStateFlow()

    @Volatile
    private var isPremiumActive: Boolean = false
    private var activeGenerationJob: Job? = null

    val usageQuotaState: StateFlow<UsageQuota> =
        usageQuotaRepository.observeUsageQuota(currentUserId)
            .catch { error ->
                Log.w(TAG, "Failed observing image usage quota", error)
                emit(UsageQuota(userId = currentUserId))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UsageQuota(userId = currentUserId),
            )

    init {
        viewModelScope.launch {
            val loaded = galleryStorage.loadGallery()
            _gallery.value = loaded
            if (_uiState.value is ImageGenUiState.Idle && loaded.isNotEmpty()) {
                _uiState.value = ImageGenUiState.Success(loaded.first())
            }
        }
    }

    fun updatePremiumStatus(active: Boolean) {
        isPremiumActive = active
    }

    fun currentQuotaEvaluation(): ImageQuotaCheckResult =
        UsageQuotaRepository.evaluateImageGenerationQuota(
            quota = usageQuotaState.value,
            isPremiumActive = isPremiumActive,
            requestedImages = 1,
        )

    fun onPromptChanged(value: String) {
        _promptText.value = value
    }

    fun clearEditingSource() {
        _editingSourceItem.value = null
    }

    fun selectGalleryItem(item: GeneratedImageItem) {
        _uiState.value = ImageGenUiState.Success(item)
    }

    fun prepareRegenerateWithEditedPrompt(item: GeneratedImageItem) {
        _promptText.value = item.prompt
        _editingSourceItem.value = item
        _statusBanner.value = "Loaded prompt & reference image. Edit the prompt below and tap Generate Image."
    }

    fun generateImage() {
        // Guard against duplicate accidental taps while a generation is already running
        if (activeGenerationJob?.isActive == true || _uiState.value is ImageGenUiState.Generating) {
            return
        }

        val prompt = _promptText.value.trim()
        if (prompt.isEmpty()) {
            _statusBanner.value = "Please enter an image prompt before generating."
            return
        }

        val quotaCheck = UsageQuotaRepository.evaluateImageGenerationQuota(
            quota = usageQuotaState.value,
            isPremiumActive = isPremiumActive,
            requestedImages = 1,
        )
        if (!quotaCheck.allowed) {
            _uiState.value = ImageGenUiState.Error(
                prompt = prompt,
                message = quotaCheck.blockReason
                    ?: "Free image-generation allowance reached. Upgrade to Aetheron AI Premium (₹19).",
            )
            return
        }

        val sourceItem = _editingSourceItem.value
        val requestId = "img_${UUID.randomUUID()}"

        activeGenerationJob = viewModelScope.launch {
            _statusBanner.value = null
            _uiState.value = ImageGenUiState.Generating(
                prompt = prompt,
                isRegeneration = sourceItem != null,
            )

            try {
                val referenceBitmap = sourceItem?.let { galleryStorage.decodeBitmap(it) }
                val bitmap = geminiImageRepository.generateImage(
                    prompt = prompt,
                    sourceBitmap = referenceBitmap,
                )

                val savedItem = galleryStorage.saveGeneratedBitmap(
                    id = requestId,
                    prompt = prompt,
                    bitmap = bitmap,
                )
                _gallery.value = listOf(savedItem) + _gallery.value.filterNot { it.id == savedItem.id }
                _editingSourceItem.value = null
                _uiState.value = ImageGenUiState.Success(savedItem)

                // Count ONLY after Gemini image synthesis succeeds (idempotent per requestId)
                usageQuotaRepository.recordSuccessfulImageGeneration(
                    userId = currentUserId,
                    requestId = requestId,
                ).onFailure { err ->
                    Log.w(TAG, "Image usage sync warning", err)
                }
            } catch (e: CancellationException) {
                // Cancelled by user: never deduct credit
                val fallbackItem = _gallery.value.firstOrNull()
                _uiState.value = if (fallbackItem != null) {
                    ImageGenUiState.Success(fallbackItem)
                } else {
                    ImageGenUiState.Idle
                }
                _statusBanner.value = "Generation cancelled. No image credit was deducted."
                throw e
            } catch (e: Exception) {
                // Failed generation: never deduct credit
                _uiState.value = ImageGenUiState.Error(
                    prompt = prompt,
                    message = e.message ?: "Image generation failed. No image credit was deducted.",
                )
            }
        }
    }

    fun cancelGeneration() {
        val job = activeGenerationJob
        if (job?.isActive == true) {
            job.cancel(CancellationException("User cancelled image generation"))
        }
    }

    fun retryFailedGeneration() {
        val err = _uiState.value as? ImageGenUiState.Error ?: return
        _promptText.value = err.prompt
        generateImage()
    }

    fun saveItemToGallery(item: GeneratedImageItem) {
        viewModelScope.launch {
            galleryStorage.saveToDeviceGallery(item)
                .onSuccess { msg -> _statusBanner.value = msg }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "Unable to save image to device gallery."
                }
        }
    }

    fun shareItem(item: GeneratedImageItem) {
        viewModelScope.launch {
            val intent = galleryStorage.createShareIntent(item)
            if (intent != null) {
                _pendingShareIntent.value = intent
            } else {
                _statusBanner.value = "Unable to prepare image for sharing."
            }
        }
    }

    fun consumeShareIntent() {
        _pendingShareIntent.value = null
    }

    fun deleteGalleryItem(item: GeneratedImageItem) {
        viewModelScope.launch {
            val updated = galleryStorage.deleteItem(item.id)
            _gallery.value = updated
            if (_editingSourceItem.value?.id == item.id) {
                _editingSourceItem.value = null
            }
            val currentSuccess = (_uiState.value as? ImageGenUiState.Success)?.item
            if (currentSuccess?.id == item.id) {
                _uiState.value = updated.firstOrNull()?.let { ImageGenUiState.Success(it) } ?: ImageGenUiState.Idle
            }
        }
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }
}
