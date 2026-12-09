package com.example.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Paid
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.document.DocumentAttachmentParser
import com.example.data.repository.AetheronFirestoreRepository
import com.example.data.repository.GeminiAiRepository
import com.example.data.repository.GeminiImageRepository
import com.example.data.repository.GeneratedImageStorage
import com.example.data.repository.LocalServicePrefs
import com.example.data.repository.UsageQuotaRepository
import com.example.earn.EarnRepository
import com.example.model.UserPreferences
import com.example.payment.PaymentRepository
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutWithCleanup
import com.example.ui.chat.AetheronViewModel
import com.example.ui.chat.ChatScreen
import com.example.ui.chat.DataLoadState
import com.example.ui.components.FloatingAssistantBubbleOverlay
import com.example.ui.earn.EarnScreen
import com.example.ui.earn.EarnViewModel
import com.example.ui.imagegen.ImageGenScreen
import com.example.ui.imagegen.ImageGenViewModel
import com.example.ui.payment.PaymentViewModel
import com.example.ui.premium.PremiumScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.RoyalAbyss
import com.example.ui.theme.RoyalMidnight
import com.example.ui.theme.RoyalSapphireElevated
import com.example.voice.ListeningMode
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

const val ROUTE_ASSISTANT = "assistant"
const val ROUTE_IMAGES = "images"
const val ROUTE_EARN = "earn"
const val ROUTE_PREMIUM = "premium"
const val ROUTE_SETTINGS = "settings"

private enum class AetheronDest(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    ASSISTANT(
        route = ROUTE_ASSISTANT,
        labelRes = R.string.nav_assistant,
        selectedIcon = Icons.Filled.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome,
        testTag = "nav_assistant",
    ),
    IMAGES(
        route = ROUTE_IMAGES,
        labelRes = R.string.nav_images,
        selectedIcon = Icons.Filled.Image,
        unselectedIcon = Icons.Outlined.Image,
        testTag = "nav_images",
    ),
    EARN(
        route = ROUTE_EARN,
        labelRes = R.string.nav_earn,
        selectedIcon = Icons.Filled.Paid,
        unselectedIcon = Icons.Outlined.Paid,
        testTag = "nav_earn",
    ),
    PREMIUM(
        route = ROUTE_PREMIUM,
        labelRes = R.string.nav_premium,
        selectedIcon = Icons.Filled.WorkspacePremium,
        unselectedIcon = Icons.Outlined.WorkspacePremium,
        testTag = "nav_premium",
    ),
    SETTINGS(
        route = ROUTE_SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_settings",
    ),
}

@Composable
fun AppNavigation(
    incomingQuickPrompt: String? = null,
    incomingStartVoice: Boolean = false,
    onConsumeIncomingExtras: () -> Unit = {},
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedAetheronShell(
                currentUserId = user.uid,
                userEmail = user.email,
                incomingQuickPrompt = incomingQuickPrompt,
                incomingStartVoice = incomingStartVoice,
                onConsumeIncomingExtras = onConsumeIncomingExtras,
            )
        }
    }
}

@Composable
private fun AuthenticatedAetheronShell(
    currentUserId: String,
    userEmail: String?,
    incomingQuickPrompt: String?,
    incomingStartVoice: Boolean,
    onConsumeIncomingExtras: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val aetheronViewModel: AetheronViewModel = viewModel(
        key = "aetheron_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                AetheronViewModel(
                    application = app,
                    currentUserId = currentUserId,
                    firestoreRepository = AetheronFirestoreRepository(db),
                    usageQuotaRepository = UsageQuotaRepository(db),
                    geminiRepository = GeminiAiRepository(),
                    localServicePrefs = LocalServicePrefs(app),
                    documentParser = DocumentAttachmentParser(app),
                )
            }
        },
    )

    val paymentViewModel: PaymentViewModel = viewModel(
        key = "payment_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                PaymentViewModel(
                    currentUserId = currentUserId,
                    firestoreRepository = AetheronFirestoreRepository(db),
                    paymentRepository = PaymentRepository(app),
                )
            }
        },
    )

    val earnViewModel: EarnViewModel = viewModel(
        key = "earn_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                EarnViewModel(
                    currentUserId = currentUserId,
                    firestoreRepository = AetheronFirestoreRepository(db),
                    earnRepository = EarnRepository(),
                )
            }
        },
    )

    val imageGenViewModel: ImageGenViewModel = viewModel(
        key = "image_gen_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                ImageGenViewModel(
                    application = app,
                    currentUserId = currentUserId,
                    usageQuotaRepository = UsageQuotaRepository(db),
                    geminiImageRepository = GeminiImageRepository(),
                    galleryStorage = GeneratedImageStorage(app, currentUserId),
                )
            }
        },
    )

    val prefsState by aetheronViewModel.preferencesState.collectAsStateWithLifecycle()
    val chatState by aetheronViewModel.chatHistoryState.collectAsStateWithLifecycle()
    val streamState by aetheronViewModel.streamState.collectAsStateWithLifecycle()
    val usageQuota by aetheronViewModel.usageQuotaState.collectAsStateWithLifecycle()
    val quotaExceededPrompt by aetheronViewModel.quotaExceededPrompt.collectAsStateWithLifecycle()
    val statusBanner by aetheronViewModel.statusBanner.collectAsStateWithLifecycle()
    val pendingAttachments by aetheronViewModel.pendingAttachments.collectAsStateWithLifecycle()
    val pendingAppLaunch by aetheronViewModel.pendingAppLaunch.collectAsStateWithLifecycle()
    val ttsPlaybackState by aetheronViewModel.ttsPlaybackState.collectAsStateWithLifecycle()
    val listeningMode by aetheronViewModel.listeningMode.collectAsStateWithLifecycle()
    val partialTranscript by aetheronViewModel.partialTranscript.collectAsStateWithLifecycle()
    val paymentUiState by paymentViewModel.uiState.collectAsStateWithLifecycle()
    val earnUiState by earnViewModel.uiState.collectAsStateWithLifecycle()
    val imageUiState by imageGenViewModel.uiState.collectAsStateWithLifecycle()
    val imageGallery by imageGenViewModel.gallery.collectAsStateWithLifecycle()
    val imagePromptText by imageGenViewModel.promptText.collectAsStateWithLifecycle()
    val imageEditingSource by imageGenViewModel.editingSourceItem.collectAsStateWithLifecycle()
    val imageStatusBanner by imageGenViewModel.statusBanner.collectAsStateWithLifecycle()
    val imageShareIntent by imageGenViewModel.pendingShareIntent.collectAsStateWithLifecycle()

    val currentPrefs = (prefsState as? DataLoadState.Success)?.data ?: UserPreferences(userId = currentUserId)

    LaunchedEffect(paymentUiState.entitlement.active) {
        aetheronViewModel.updatePremiumStatus(paymentUiState.entitlement.active)
        imageGenViewModel.updatePremiumStatus(paymentUiState.entitlement.active)
    }

    // Lifecycle-aware battery conservation
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        aetheronViewModel.onLifecycleStopped()
    }

    var pendingVoiceAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                pendingVoiceAction?.invoke()
            } else {
                aetheronViewModel.setWakePhraseEnabled(false, hasRecordAudioPermission = false)
            }
            pendingVoiceAction = null
        },
    )

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { _ -> },
    )

    fun runWithMicPermission(action: () -> Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            action()
        } else {
            pendingVoiceAction = action
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(currentPrefs.wakePhraseEnabled) {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        aetheronViewModel.syncWakeListenerWithPermission(hasMic)
    }

    LaunchedEffect(incomingQuickPrompt, incomingStartVoice) {
        if (!incomingQuickPrompt.isNullOrBlank()) {
            aetheronViewModel.sendCommand(incomingQuickPrompt)
            onConsumeIncomingExtras()
        } else if (incomingStartVoice) {
            runWithMicPermission { aetheronViewModel.startVoiceCommand() }
            onConsumeIncomingExtras()
        }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_ASSISTANT

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = RoyalMidnight,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = RoyalAbyss) {
                        AetheronDest.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ChampagneGold,
                                    selectedTextColor = ChampagneGold,
                                    indicatorColor = RoyalSapphireElevated,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (useRail) {
                        NavigationRail(containerColor = RoyalAbyss) {
                            AetheronDest.entries.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTo(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes),
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = ChampagneGold,
                                        selectedTextColor = ChampagneGold,
                                        indicatorColor = RoyalSapphireElevated,
                                    ),
                                    modifier = Modifier.testTag(dest.testTag),
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_ASSISTANT,
                        modifier = Modifier.weight(1f),
                    ) {
                        composable(ROUTE_ASSISTANT) {
                            ChatScreen(
                                preferencesState = prefsState,
                                chatHistoryState = chatState,
                                streamState = streamState,
                                usageQuota = usageQuota,
                                quotaExceededPrompt = quotaExceededPrompt,
                                statusBanner = statusBanner,
                                pendingAttachments = pendingAttachments,
                                pendingAppLaunch = pendingAppLaunch,
                                ttsPlaybackState = ttsPlaybackState,
                                listeningMode = listeningMode,
                                partialTranscript = partialTranscript,
                                isPremiumActive = paymentUiState.entitlement.active,
                                onSendCommand = aetheronViewModel::sendCommand,
                                onRequestVoiceCommand = {
                                    runWithMicPermission { aetheronViewModel.startVoiceCommand() }
                                },
                                onStopVoice = aetheronViewModel::stopVoiceListening,
                                onSpeakText = aetheronViewModel::speakText,
                                onPauseSpeaking = aetheronViewModel::pauseSpeaking,
                                onResumeSpeaking = aetheronViewModel::resumeSpeaking,
                                onReplayLastSpoken = aetheronViewModel::replayLastSpoken,
                                onStopSpeaking = aetheronViewModel::stopSpeaking,
                                onSelectLanguage = aetheronViewModel::updateLanguage,
                                onSelectVoice = aetheronViewModel::updateVoice,
                                onAttachFileUris = aetheronViewModel::attachFileUris,
                                onRemoveAttachment = aetheronViewModel::removePendingAttachment,
                                onDismissBanner = aetheronViewModel::dismissBanner,
                                onDismissQuotaPrompt = aetheronViewModel::dismissQuotaPrompt,
                                onClearStreamError = aetheronViewModel::clearStreamError,
                                onConfirmAppLaunch = aetheronViewModel::confirmAppLaunch,
                                onDismissAppLaunch = aetheronViewModel::dismissAppLaunch,
                                onNavigateToPremium = { navigateTo(ROUTE_PREMIUM) },
                            )
                        }

                        composable(ROUTE_IMAGES) {
                            ImageGenScreen(
                                uiState = imageUiState,
                                gallery = imageGallery,
                                promptText = imagePromptText,
                                editingSourceItem = imageEditingSource,
                                usageQuota = usageQuota,
                                isPremiumActive = paymentUiState.entitlement.active,
                                statusBanner = imageStatusBanner,
                                pendingShareIntent = imageShareIntent,
                                onPromptChanged = imageGenViewModel::onPromptChanged,
                                onGenerateClicked = imageGenViewModel::generateImage,
                                onCancelClicked = imageGenViewModel::cancelGeneration,
                                onRetryClicked = imageGenViewModel::retryFailedGeneration,
                                onSaveClicked = imageGenViewModel::saveItemToGallery,
                                onShareClicked = imageGenViewModel::shareItem,
                                onConsumeShareIntent = imageGenViewModel::consumeShareIntent,
                                onEditAndRegenerateClicked = imageGenViewModel::prepareRegenerateWithEditedPrompt,
                                onClearEditingSource = imageGenViewModel::clearEditingSource,
                                onSelectGalleryItem = imageGenViewModel::selectGalleryItem,
                                onDeleteGalleryItem = imageGenViewModel::deleteGalleryItem,
                                onDismissBanner = imageGenViewModel::dismissBanner,
                                onNavigateToPremium = { navigateTo(ROUTE_PREMIUM) },
                            )
                        }

                        composable(ROUTE_EARN) {
                            EarnScreen(
                                uiState = earnUiState,
                                onToggleConsent = earnViewModel::setSurveyConsent,
                                onRefreshSurveys = earnViewModel::refreshSurveys,
                                onStartSurvey = earnViewModel::startSurvey,
                                onConsumeLaunchUrl = earnViewModel::consumeLaunchUrl,
                                onSubmitWithdrawal = earnViewModel::submitWithdrawal,
                                onResetWithdrawalState = earnViewModel::resetWithdrawalState,
                                onDismissBanner = earnViewModel::dismissBanner,
                            )
                        }

                        composable(ROUTE_PREMIUM) {
                            PremiumScreen(
                                uiState = paymentUiState,
                                usageQuota = usageQuota,
                                onUnlockPremiumClicked = paymentViewModel::onUnlockPremiumClicked,
                                onConsentChanged = paymentViewModel::setRecurringConsent,
                                onBuildAuthorizedGatewayIntent = paymentViewModel::buildAuthorizedGatewayIntent,
                                onGatewayActivityResult = paymentViewModel::onGatewayActivityResult,
                                onRecheckOrderStatus = paymentViewModel::recheckOrderStatus,
                                onResetFlowState = paymentViewModel::resetFlowState,
                            )
                        }

                        composable(ROUTE_SETTINGS) {
                            SettingsScreen(
                                userEmail = userEmail,
                                preferencesState = prefsState,
                                onSelectLanguage = aetheronViewModel::updateLanguage,
                                onSelectVoice = aetheronViewModel::updateVoice,
                                onPreviewVoice = aetheronViewModel::previewVoice,
                                onUpdateSpeechRate = aetheronViewModel::updateSpeechRate,
                                onUpdateSpeechPitch = aetheronViewModel::updateSpeechPitch,
                                onToggleAutoSpeak = aetheronViewModel::setAutoSpeak,
                                onToggleWakePhrase = { enabled ->
                                    if (enabled) {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.POST_NOTIFICATIONS
                                            ) != PackageManager.PERMISSION_GRANTED
                                        ) {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                        runWithMicPermission {
                                            aetheronViewModel.setWakePhraseEnabled(true, hasRecordAudioPermission = true)
                                        }
                                    } else {
                                        aetheronViewModel.setWakePhraseEnabled(false, hasRecordAudioPermission = true)
                                    }
                                },
                                onToggleFloatingBubble = aetheronViewModel::setFloatingBubbleEnabled,
                                onLaunchSystemBubble = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.POST_NOTIFICATIONS
                                        ) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                    aetheronViewModel.launchSystemAssistantBubble()
                                },
                                onClearHistory = aetheronViewModel::clearChatHistory,
                                onSignOut = {
                                    aetheronViewModel.stopSpeaking()
                                    aetheronViewModel.stopVoiceListening()
                                    signOutWithCleanup(credentialManager, scope)
                                },
                            )
                        }
                    }
                }

                FloatingAssistantBubbleOverlay(
                    visible = currentPrefs.floatingBubbleEnabled,
                    isListening = listeningMode != ListeningMode.IDLE,
                    onVoiceTrigger = {
                        navigateTo(ROUTE_ASSISTANT)
                        runWithMicPermission { aetheronViewModel.startVoiceCommand() }
                    },
                    onQuickPromptSubmit = { quickPrompt ->
                        navigateTo(ROUTE_ASSISTANT)
                        aetheronViewModel.sendCommand(quickPrompt)
                    },
                    onLaunchSystemBubble = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        aetheronViewModel.launchSystemAssistantBubble()
                    },
                )
            }
        }
    }
}
