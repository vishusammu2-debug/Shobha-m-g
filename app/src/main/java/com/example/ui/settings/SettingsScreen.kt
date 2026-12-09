package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BubbleChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.LanguageOption
import com.example.model.UserPreferences
import com.example.model.VoiceProfile
import com.example.ui.chat.DataLoadState
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.DeepSapphireContainer
import com.example.ui.theme.ElectricAzure
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.RoyalAbyss
import com.example.ui.theme.RoyalMidnight
import com.example.ui.theme.RoyalSapphireBorder
import com.example.ui.theme.RoyalSapphireSurface
import com.example.ui.theme.VerifiedEmerald
import com.example.voice.VoiceCommandRouter
import java.util.Locale

@Composable
fun SettingsScreen(
    userEmail: String?,
    preferencesState: DataLoadState<UserPreferences>,
    onSelectLanguage: (LanguageOption) -> Unit,
    onSelectVoice: (VoiceProfile) -> Unit,
    onPreviewVoice: (VoiceProfile) -> Unit,
    onUpdateSpeechRate: (Float) -> Unit,
    onUpdateSpeechPitch: (Float) -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onToggleWakePhrase: (Boolean) -> Unit,
    onToggleFloatingBubble: (Boolean) -> Unit,
    onLaunchSystemBubble: () -> Unit,
    onClearHistory: () -> Unit,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = (preferencesState as? DataLoadState.Success)?.data ?: UserPreferences()
    val activeLang = LanguageOption.fromCode(prefs.languageCode)
    val activeVoice = VoiceProfile.fromId(prefs.selectedVoiceId)
    val deviceDiagnostics = remember(context) { VoiceCommandRouter.readDeviceDiagnostics(context) }

    var showClearConfirm by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(RoyalMidnight, RoyalAbyss, RoyalMidnight))),
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .align(Alignment.Center)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "AETHERON SETTINGS",
                style = MaterialTheme.typography.headlineMedium,
                color = ChampagneGold,
            )

            // Battery & Low-RAM Optimization Diagnostics (e.g. Realme C53)
            Card(
                colors = CardDefaults.cardColors(containerColor = RoyalSapphireSurface),
                border = BorderStroke(1.dp, VerifiedEmerald.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("battery_diagnostics_card"),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Battery & Device Optimization",
                        style = MaterialTheme.typography.titleMedium,
                        color = ChampagneGold,
                    )
                    Text(
                        text = "Live Battery: ${deviceDiagnostics.batteryPercent}% (${if (deviceDiagnostics.isCharging) "Charging" else "On Battery"}) • " +
                            "Power Saver: ${if (deviceDiagnostics.powerSaveMode) "Active" else "Off"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = VerifiedEmerald,
                    )
                    Text(
                        text = "Available RAM: ${deviceDiagnostics.availableMemoryMb} MB / ${deviceDiagnostics.totalMemoryMb} MB" +
                            if (deviceDiagnostics.isLowRamDevice) " (Low-RAM Tier)" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = ElectricAzure,
                    )
                    Text(
                        text = "• Voice capture stops automatically when backgrounded (unless always-on wake service is toggled).\n" +
                            "• PDF rendering & image scaling execute on Dispatchers.IO with zero polling loops.\n" +
                            "• Bubble animations pause off-screen for light-use efficiency.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Voice & Wake Controls
            Card(
                colors = CardDefaults.cardColors(containerColor = RoyalSapphireSurface),
                border = BorderStroke(1.dp, RoyalSapphireBorder),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Voice, Wake Phrase & Bubble",
                        style = MaterialTheme.typography.titleMedium,
                        color = ChampagneGold,
                    )

                    ToggleRow(
                        icon = Icons.AutoMirrored.Filled.VolumeUp,
                        title = "Speak-Back All Responses",
                        subtitle = "Automatically read Gemini replies aloud in ${activeLang.englishName}",
                        checked = prefs.autoSpeakEnabled,
                        onCheckedChange = onToggleAutoSpeak,
                        testTag = "toggle_auto_speak",
                    )

                    HorizontalDivider(color = RoyalSapphireBorder.copy(alpha = 0.6f))

                    ToggleRow(
                        icon = Icons.Filled.GraphicEq,
                        title = "\"Hey Aetheron\" Wake Phrase",
                        subtitle = "Listen hands-free for \"Hey Aetheron\" or \"ಹೇ ಎಥೆರಾನ್\" (requires mic permission)",
                        checked = prefs.wakePhraseEnabled,
                        onCheckedChange = onToggleWakePhrase,
                        testTag = "toggle_wake_phrase",
                    )

                    HorizontalDivider(color = RoyalSapphireBorder.copy(alpha = 0.6f))

                    ToggleRow(
                        icon = Icons.Filled.BubbleChart,
                        title = "Floating Assistant Bubble",
                        subtitle = "Show draggable royal assistant orb for quick voice & text commands",
                        checked = prefs.floatingBubbleEnabled,
                        onCheckedChange = onToggleFloatingBubble,
                        testTag = "toggle_floating_bubble",
                    )

                    OutlinedButton(
                        onClick = onLaunchSystemBubble,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("launch_system_bubble_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("Pop Out Android Notification Bubble")
                    }
                }
            }

            // Speech Rate & Pitch Tuning
            Card(
                colors = CardDefaults.cardColors(containerColor = RoyalSapphireSurface),
                border = BorderStroke(1.dp, RoyalSapphireBorder),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Voice Cadence Tuning",
                        style = MaterialTheme.typography.titleMedium,
                        color = ChampagneGold,
                    )
                    Text(
                        text = "Speech Rate: ${String.format(Locale.US, "%.2fx", prefs.speechRate)}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Slider(
                        value = prefs.speechRate.toFloat(),
                        onValueChange = onUpdateSpeechRate,
                        valueRange = 0.6f..1.6f,
                        colors = SliderDefaults.colors(
                            thumbColor = ChampagneGold,
                            activeTrackColor = ChampagneGold,
                        ),
                    )
                    Text(
                        text = "Voice Pitch: ${String.format(Locale.US, "%.2fx", prefs.speechPitch)}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Slider(
                        value = prefs.speechPitch.toFloat(),
                        onValueChange = onUpdateSpeechPitch,
                        valueRange = 0.6f..1.6f,
                        colors = SliderDefaults.colors(
                            thumbColor = ElectricAzure,
                            activeTrackColor = ElectricAzure,
                        ),
                    )
                }
            }

            // 12 Selectable Voices
            Card(
                colors = CardDefaults.cardColors(containerColor = RoyalSapphireSurface),
                border = BorderStroke(1.dp, RoyalSapphireBorder),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, tint = ChampagneGold)
                        Text(
                            text = "Selectable Voices (${VoiceProfile.CURATED_VOICES.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = ChampagneGold,
                        )
                    }
                    VoiceProfile.CURATED_VOICES.forEach { voice ->
                        val selected = voice.id == activeVoice.id
                        OutlinedCard(
                            border = BorderStroke(
                                1.dp,
                                if (selected) ChampagneGold else RoyalSapphireBorder,
                            ),
                            colors = CardDefaults.outlinedCardColors(
                                containerColor = if (selected) DeepSapphireContainer else RoyalAbyss,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectVoice(voice) }
                                .testTag("settings_voice_${voice.id}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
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
                                        text = voice.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = { onPreviewVoice(voice) },
                                    modifier = Modifier.testTag("preview_voice_${voice.id}"),
                                ) {
                                    Icon(
                                        Icons.Filled.PlayArrow,
                                        contentDescription = "Preview ${voice.displayName}",
                                        tint = ElectricAzure,
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        Icons.Filled.CheckCircle,
                                        contentDescription = "Selected voice",
                                        tint = ChampagneGold,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 17 Languages (including Kannada)
            Card(
                colors = CardDefaults.cardColors(containerColor = RoyalSapphireSurface),
                border = BorderStroke(1.dp, RoyalSapphireBorder),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Translate, contentDescription = null, tint = ChampagneGold)
                        Text(
                            text = "Languages (${LanguageOption.ALL_17.size} Options incl. Kannada)",
                            style = MaterialTheme.typography.titleMedium,
                            color = ChampagneGold,
                        )
                    }
                    LanguageOption.ALL_17.forEach { lang ->
                        val selected = lang.code == activeLang.code
                        OutlinedCard(
                            border = BorderStroke(
                                1.dp,
                                if (selected) ChampagneGold else RoyalSapphireBorder,
                            ),
                            colors = CardDefaults.outlinedCardColors(
                                containerColor = if (selected) DeepSapphireContainer else RoyalAbyss,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectLanguage(lang) }
                                .testTag("settings_lang_${lang.code}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${lang.nativeName} • ${lang.englishName} (${lang.code})",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (selected) ChampagneGold else MaterialTheme.colorScheme.onSurface,
                                )
                                if (selected) {
                                    Icon(
                                        Icons.Filled.CheckCircle,
                                        contentDescription = "Selected language",
                                        tint = ChampagneGold,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Account & Data Management
            Card(
                colors = CardDefaults.cardColors(containerColor = RoyalSapphireSurface),
                border = BorderStroke(1.dp, RoyalSapphireBorder),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Account & Cloud History",
                        style = MaterialTheme.typography.titleMedium,
                        color = ChampagneGold,
                    )
                    if (!userEmail.isNullOrBlank()) {
                        Text(
                            text = "Signed in as $userEmail",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = { showClearConfirm = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("clear_history_button"),
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("Clear Cloud Chat History")
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorCrimson),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sign_out_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("Sign Out")
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear Chat History?") },
            text = { Text("This deletes all saved Aetheron AI conversation turns from your cloud account.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClearHistory()
                    },
                ) {
                    Text("Clear", color = ErrorCrimson)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun ToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = ElectricAzure)
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = RoyalMidnight,
                checkedTrackColor = ChampagneGold,
            ),
            modifier = Modifier.testTag(testTag),
        )
    }
}
