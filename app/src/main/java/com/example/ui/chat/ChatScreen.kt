package com.example.ui.chat

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.document.ParsedAttachment
import com.example.model.ChatMessage
import com.example.model.LanguageOption
import com.example.model.UsageQuota
import com.example.model.UserPreferences
import com.example.model.VoiceProfile
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.DeepSapphireContainer
import com.example.ui.theme.ElectricAzure
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.RoyalAbyss
import com.example.ui.theme.RoyalMidnight
import com.example.ui.theme.RoyalSapphireBorder
import com.example.ui.theme.RoyalSapphireElevated
import com.example.ui.theme.RoyalSapphireSurface
import com.example.ui.theme.VerifiedEmerald
import com.example.voice.ListeningMode
import com.example.voice.PendingAppLaunchConfirmation
import com.example.voice.TtsPlaybackState

private val SUPPORTED_DOC_MIME_TYPES = arrayOf(
    "application/pdf",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "text/plain",
    "text/markdown",
    "text/csv",
    "image/*",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    preferencesState: DataLoadState<UserPreferences>,
    chatHistoryState: DataLoadState<List<ChatMessage>>,
    streamState: StreamUiState,
    usageQuota: UsageQuota,
    quotaExceededPrompt: String?,
    statusBanner: String?,
    pendingAttachments: List<ParsedAttachment>,
    pendingAppLaunch: PendingAppLaunchConfirmation?,
    ttsPlaybackState: TtsPlaybackState,
    listeningMode: ListeningMode,
    partialTranscript: String,
    isPremiumActive: Boolean,
    onSendCommand: (String) -> Unit,
    onRequestVoiceCommand: () -> Unit,
    onStopVoice: () -> Unit,
    onSpeakText: (String) -> Unit,
    onPauseSpeaking: () -> Unit,
    onResumeSpeaking: () -> Unit,
    onReplayLastSpoken: () -> Unit,
    onStopSpeaking: () -> Unit,
    onSelectLanguage: (LanguageOption) -> Unit,
    onSelectVoice: (VoiceProfile) -> Unit,
    onAttachFileUris: (List<android.net.Uri>) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onDismissBanner: () -> Unit,
    onDismissQuotaPrompt: () -> Unit,
    onClearStreamError: () -> Unit,
    onConfirmAppLaunch: () -> Unit,
    onDismissAppLaunch: () -> Unit,
    onNavigateToPremium: () -> Unit,
) {
    val prefs = (preferencesState as? DataLoadState.Success)?.data ?: UserPreferences()
    val activeLang = LanguageOption.fromCode(prefs.languageCode)
    val activeVoice = VoiceProfile.fromId(prefs.selectedVoiceId)

    var inputText by remember { mutableStateOf("") }
    var showLanguageSheet by remember { mutableStateOf(false) }
    var showVoiceSheet by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val messages = (chatHistoryState as? DataLoadState.Success)?.data.orEmpty()

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) onAttachFileUris(listOf(uri))
        },
    )

    val singleDocPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) onAttachFileUris(listOf(uri))
        },
    )

    val multiDocPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris ->
            if (uris.isNotEmpty()) onAttachFileUris(uris)
        },
    )

    LaunchedEffect(messages.size, streamState) {
        val total = messages.size + if (streamState is StreamUiState.Streaming) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(RoyalMidnight, RoyalAbyss, RoyalMidnight))),
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .align(Alignment.Center),
        ) {
            // Royal Header, Plan Counter & Quick Controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "AETHERON AI",
                                style = MaterialTheme.typography.headlineMedium,
                                color = ChampagneGold,
                            )
                            if (isPremiumActive) {
                                Text(
                                    text = "PREMIUM ACTIVE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RoyalMidnight,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(VerifiedEmerald)
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                        .testTag("chat_premium_badge"),
                                )
                            }
                        }
                        Text(
                            text = if (prefs.wakePhraseEnabled) {
                                "Wake phrase active: \"Hey Aetheron\""
                            } else {
                                "Voice, Math, Science & Document AI"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (!isPremiumActive) {
                        TextButton(
                            onClick = onNavigateToPremium,
                            modifier = Modifier.testTag("chat_upgrade_button"),
                        ) {
                            Text("Upgrade ₹19", color = ChampagneGold)
                        }
                    }
                }

                // Unlimited AI Questions active for all users; no question limits or counters shown.

                // Language & Voice chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AssistChip(
                        onClick = { showLanguageSheet = true },
                        label = { Text("${activeLang.nativeName} (${activeLang.englishName})") },
                        leadingIcon = {
                            Icon(Icons.Filled.Translate, contentDescription = null, tint = ElectricAzure)
                        },
                        colors = AssistChipDefaults.assistChipColors(containerColor = RoyalSapphireSurface),
                        border = BorderStroke(1.dp, RoyalSapphireBorder),
                        modifier = Modifier.testTag("language_selector_chip"),
                    )
                    AssistChip(
                        onClick = { showVoiceSheet = true },
                        label = { Text(activeVoice.displayName) },
                        leadingIcon = {
                            Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, tint = ChampagneGold)
                        },
                        colors = AssistChipDefaults.assistChipColors(containerColor = RoyalSapphireSurface),
                        border = BorderStroke(1.dp, RoyalSapphireBorder),
                        modifier = Modifier.testTag("voice_selector_chip"),
                    )
                }

                // Voice Playback Controls (Play / Pause / Resume / Stop / Replay)
                AnimatedVisibility(visible = ttsPlaybackState.canReplay || ttsPlaybackState.isSpeaking || ttsPlaybackState.isPaused) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DeepSapphireContainer),
                        border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tts_playback_bar"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = when {
                                    ttsPlaybackState.isSpeaking -> "Speaking reply (${ttsPlaybackState.currentChunkIndex + 1}/${ttsPlaybackState.totalChunks.coerceAtLeast(1)})"
                                    ttsPlaybackState.isPaused -> "Voice paused"
                                    else -> "Voice ready to replay"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = ChampagneGold,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (ttsPlaybackState.isSpeaking) {
                                    IconButton(
                                        onClick = onPauseSpeaking,
                                        modifier = Modifier.testTag("tts_pause_button"),
                                    ) {
                                        Icon(Icons.Filled.Pause, contentDescription = "Pause spoken answer", tint = ChampagneGold)
                                    }
                                } else if (ttsPlaybackState.isPaused) {
                                    IconButton(
                                        onClick = onResumeSpeaking,
                                        modifier = Modifier.testTag("tts_resume_button"),
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = "Resume spoken answer", tint = VerifiedEmerald)
                                    }
                                }
                                IconButton(
                                    onClick = onReplayLastSpoken,
                                    modifier = Modifier.testTag("tts_replay_button"),
                                ) {
                                    Icon(Icons.Filled.Replay, contentDescription = "Replay spoken answer", tint = ElectricAzure)
                                }
                                if (ttsPlaybackState.isSpeaking || ttsPlaybackState.isPaused) {
                                    IconButton(
                                        onClick = onStopSpeaking,
                                        modifier = Modifier.testTag("tts_stop_button"),
                                    ) {
                                        Icon(Icons.Filled.StopCircle, contentDescription = "Stop spoken answer", tint = ChampagneGold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!quotaExceededPrompt.isNullOrBlank()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = DeepSapphireContainer),
                    border = BorderStroke(1.5.dp, ChampagneGold),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("quota_exceeded_banner"),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = quotaExceededPrompt,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onNavigateToPremium,
                                colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = RoyalMidnight),
                                modifier = Modifier.height(40.dp),
                            ) {
                                Text("Upgrade to Premium (₹19)")
                            }
                            TextButton(onClick = onDismissQuotaPrompt) {
                                Text("Dismiss")
                            }
                        }
                    }
                }
            }

            if (!statusBanner.isNullOrBlank()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = RoyalSapphireElevated),
                    border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = statusBanner,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onDismissBanner) {
                            Icon(Icons.Filled.Close, contentDescription = "Dismiss notice")
                        }
                    }
                }
            }

            AnimatedVisibility(visible = listeningMode != ListeningMode.IDLE) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = DeepSapphireContainer),
                    border = BorderStroke(1.dp, ChampagneGold),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = ChampagneGold)
                            Column {
                                Text(
                                    text = if (listeningMode == ListeningMode.COMMAND_CAPTURING) {
                                        "Listening (${activeLang.nativeName})..."
                                    } else {
                                        "Wake Listener Active: Say \"Hey Aetheron\""
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ChampagneGold,
                                )
                                if (partialTranscript.isNotBlank()) {
                                    Text(
                                        text = partialTranscript,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                        TextButton(onClick = onStopVoice) {
                            Text("Pause")
                        }
                    }
                }
            }

            // Conversation list
            Box(modifier = Modifier.weight(1f)) {
                when (chatHistoryState) {
                    is DataLoadState.Loading -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = ChampagneGold)
                        }
                    }
                    is DataLoadState.Error -> {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = chatHistoryState.message,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    is DataLoadState.Success -> {
                        if (messages.isEmpty() && streamState is StreamUiState.Idle) {
                            EmptyAssistantHero(
                                language = activeLang,
                                onSamplePrompt = { prompt -> onSendCommand(prompt) },
                            )
                        } else {
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(messages, key = { it.id.ifBlank { "${it.role}_${it.text.hashCode()}" } }) { msg ->
                                    ChatMessageBubble(
                                        message = msg,
                                        onSpeak = { onSpeakText(msg.text) },
                                    )
                                }

                                if (streamState is StreamUiState.Loading) {
                                    item(key = "streaming_loading") {
                                        StreamingPlaceholderCard("Aetheron is thinking...")
                                    }
                                } else if (streamState is StreamUiState.Streaming) {
                                    item(key = "streaming_live") {
                                        StreamingResponseCard(text = streamState.text)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (streamState is StreamUiState.Error) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.14f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = streamState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onClearStreamError) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear AI error")
                        }
                    }
                }
            }

            // Multi-file Attachment Preview Strip (PDF, DOCX, TXT, Image)
            if (pendingAttachments.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    pendingAttachments.forEach { attachment ->
                        OutlinedCard(
                            border = BorderStroke(1.dp, ElectricAzure.copy(alpha = 0.7f)),
                            colors = CardDefaults.outlinedCardColors(containerColor = RoyalSapphireElevated),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val thumb = attachment.images.firstOrNull()
                                if (thumb != null) {
                                    Image(
                                        bitmap = thumb.asImageBitmap(),
                                        contentDescription = attachment.displayName,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(8.dp)),
                                        contentScale = ContentScale.Crop,
                                    )
                                } else {
                                    Icon(
                                        Icons.Filled.Description,
                                        contentDescription = null,
                                        tint = ChampagneGold,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                Column(modifier = Modifier.widthIn(max = 170.dp)) {
                                    Text(
                                        text = attachment.displayName,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = attachment.summaryNote,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricAzure,
                                        maxLines = 1,
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveAttachment(attachment.id) },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove ${attachment.displayName}", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Command & File Upload Input Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(
                    onClick = {
                        if (isPremiumActive) {
                            multiDocPicker.launch(SUPPORTED_DOC_MIME_TYPES)
                        } else {
                            singleDocPicker.launch(SUPPORTED_DOC_MIME_TYPES)
                        }
                    },
                    modifier = Modifier.testTag("attach_document_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.AttachFile,
                        contentDescription = "Attach PDF, DOCX, TXT, or Image",
                        tint = ChampagneGold,
                    )
                }

                IconButton(
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.testTag("attach_image_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.AddPhotoAlternate,
                        contentDescription = "Attach image from gallery",
                        tint = ElectricAzure,
                    )
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Ask math, science, or file Q&A...") },
                    maxLines = 4,
                    shape = RoundedCornerShape(22.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ChampagneGold,
                        unfocusedBorderColor = RoyalSapphireBorder,
                        focusedContainerColor = RoyalSapphireSurface,
                        unfocusedContainerColor = RoyalSapphireSurface,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("command_input_field"),
                )

                FilledIconButton(
                    onClick = onRequestVoiceCommand,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (listeningMode == ListeningMode.COMMAND_CAPTURING) ChampagneGold else RoyalSapphireElevated,
                        contentColor = if (listeningMode == ListeningMode.COMMAND_CAPTURING) RoyalMidnight else ChampagneGold,
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("voice_mic_button"),
                ) {
                    Icon(Icons.Filled.Mic, contentDescription = "Speak voice command")
                }

                FilledIconButton(
                    onClick = {
                        val trimmed = inputText.trim()
                        val effectivePrompt = if (trimmed.isEmpty() && pendingAttachments.isNotEmpty()) {
                            "Analyze the attached file(s) and summarize or solve the problems step by step."
                        } else {
                            trimmed
                        }
                        if (effectivePrompt.isNotEmpty()) {
                            onSendCommand(effectivePrompt)
                            inputText = ""
                        }
                    },
                    enabled = (inputText.isNotBlank() || pendingAttachments.isNotEmpty()) &&
                        streamState !is StreamUiState.Loading &&
                        streamState !is StreamUiState.Streaming,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = LuminousSapphireOverride(),
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("send_command_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send question")
                }
            }
        }
    }

    if (pendingAppLaunch != null) {
        AlertDialog(
            onDismissRequest = onDismissAppLaunch,
            title = { Text("Open External App?") },
            text = {
                Text("Aetheron matched \"${pendingAppLaunch.appLabel}\" (${pendingAppLaunch.packageName}). Confirm before switching apps.")
            },
            confirmButton = {
                TextButton(onClick = onConfirmAppLaunch) {
                    Text("Open ${pendingAppLaunch.appLabel}", color = ChampagneGold)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissAppLaunch) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showLanguageSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLanguageSheet = false },
            containerColor = RoyalAbyss,
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    text = "Select Language (17 Supported)",
                    style = MaterialTheme.typography.titleLarge,
                    color = ChampagneGold,
                )
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier.height(380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(LanguageOption.ALL_17, key = { it.code }) { lang ->
                        val selected = lang.code == activeLang.code
                        OutlinedCard(
                            border = BorderStroke(
                                1.dp,
                                if (selected) ChampagneGold else RoyalSapphireBorder,
                            ),
                            colors = CardDefaults.outlinedCardColors(
                                containerColor = if (selected) DeepSapphireContainer else RoyalSapphireSurface,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectLanguage(lang)
                                    showLanguageSheet = false
                                }
                                .testTag("lang_option_${lang.code}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    Text(
                                        text = "${lang.nativeName} — ${lang.englishName}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (selected) ChampagneGold else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = lang.code,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (selected) {
                                    Icon(Icons.Filled.Check, contentDescription = "Selected", tint = ChampagneGold)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }

    if (showVoiceSheet) {
        ModalBottomSheet(
            onDismissRequest = { showVoiceSheet = false },
            containerColor = RoyalAbyss,
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    text = "Select Assistant Voice (${VoiceProfile.CURATED_VOICES.size} Voices)",
                    style = MaterialTheme.typography.titleLarge,
                    color = ChampagneGold,
                )
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier.height(380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(VoiceProfile.CURATED_VOICES, key = { it.id }) { voice ->
                        val selected = voice.id == activeVoice.id
                        OutlinedCard(
                            border = BorderStroke(
                                1.dp,
                                if (selected) ChampagneGold else RoyalSapphireBorder,
                            ),
                            colors = CardDefaults.outlinedCardColors(
                                containerColor = if (selected) DeepSapphireContainer else RoyalSapphireSurface,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectVoice(voice)
                                    showVoiceSheet = false
                                }
                                .testTag("voice_option_${voice.id}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = voice.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (selected) ChampagneGold else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${voice.subtitle} • Pitch ${voice.pitch}x • Speed ${voice.rate}x",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (selected) {
                                    Icon(Icons.Filled.Check, contentDescription = "Selected", tint = ChampagneGold)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun LuminousSapphireOverride() = MaterialTheme.colorScheme.primary

@Composable
private fun EmptyAssistantHero(
    language: LanguageOption,
    onSamplePrompt: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(RoundedCornerShape(22.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_aetheron_banner_1796827686417),
                contentDescription = "Aetheron AI Banner",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(16.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = ChampagneGold,
                    modifier = Modifier.size(32.dp),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = language.greeting,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        OutlinedCard(
            border = BorderStroke(1.dp, RoyalSapphireBorder),
            colors = CardDefaults.outlinedCardColors(containerColor = RoyalSapphireSurface),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSamplePrompt(language.samplePrompt) }
                .testTag("starter_prompt_card"),
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = ChampagneGold)
                Column {
                    Text(
                        text = "Try in ${language.englishName} (${language.nativeName})",
                        style = MaterialTheme.typography.labelMedium,
                        color = ChampagneGold,
                    )
                    Text(
                        text = language.samplePrompt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    onSpeak: () -> Unit,
) {
    val isUser = message.role == "user"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (isUser) DeepSapphireContainer else RoyalSapphireSurface,
            ),
            border = BorderStroke(
                1.dp,
                if (isUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else RoyalSapphireBorder,
            ),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.widthIn(max = 540.dp),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (isUser) "You" else "Aetheron AI",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isUser) ElectricAzure else ChampagneGold,
                    )
                    if (!isUser) {
                        IconButton(
                            onClick = onSpeak,
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("speak_message_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Speak response aloud",
                                tint = ChampagneGold,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                if (!message.attachmentLabel.isNullOrBlank()) {
                    Text(
                        text = "Attached: ${message.attachmentLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricAzure,
                    )
                    Spacer(Modifier.height(4.dp))
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun StreamingPlaceholderCard(label: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = RoyalSapphireSurface),
        border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = ChampagneGold)
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = ChampagneGold,
                trackColor = RoyalMidnight,
            )
        }
    }
}

@Composable
private fun StreamingResponseCard(text: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = RoyalSapphireSurface),
        border = BorderStroke(1.dp, VerifiedEmerald.copy(alpha = 0.6f)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "Aetheron AI (live)",
                style = MaterialTheme.typography.labelMedium,
                color = VerifiedEmerald,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
