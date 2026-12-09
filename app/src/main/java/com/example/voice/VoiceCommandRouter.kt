package com.example.voice

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.example.model.LanguageOption
import com.example.model.VoiceProfile
import java.util.Locale

sealed interface VoiceCommandIntent {
    data class SwitchLanguage(val language: LanguageOption) : VoiceCommandIntent
    data class SwitchVoice(val voice: VoiceProfile) : VoiceCommandIntent
    data object ReadBatteryStatus : VoiceCommandIntent
    data class RequestOpenApp(val targetAppQuery: String) : VoiceCommandIntent
    data class AiQuery(val prompt: String) : VoiceCommandIntent
}

data class PendingAppLaunchConfirmation(
    val appLabel: String,
    val packageName: String,
)

data class DeviceDiagnosticsSnapshot(
    val batteryPercent: Int,
    val isCharging: Boolean,
    val powerSaveMode: Boolean,
    val availableMemoryMb: Long,
    val totalMemoryMb: Long,
    val isLowRamDevice: Boolean,
)

object VoiceCommandRouter {

    fun parseCommand(rawInput: String): VoiceCommandIntent {
        val trimmed = rawInput.trim()
        val lower = trimmed.lowercase(Locale.ROOT)

        // 1. Language change commands (only short direct commands so full questions pass through to Gemini)
        if (trimmed.length <= 64 && (
                lower.contains("change language") ||
                    lower.contains("switch language") ||
                    lower.contains("set language") ||
                    lower.startsWith("speak in ") ||
                    lower.startsWith("language ")
                )
        ) {
            val matchedLang = LanguageOption.ALL_17.firstOrNull { lang ->
                lower.contains(lang.englishName.lowercase(Locale.ROOT)) ||
                    lower.contains(lang.nativeName.lowercase(Locale.ROOT)) ||
                    lower.contains(lang.code.lowercase(Locale.ROOT))
            }
            if (matchedLang != null) {
                return VoiceCommandIntent.SwitchLanguage(matchedLang)
            }
        }

        // 2. Voice profile change commands
        if (trimmed.length <= 64 && (
                lower.contains("change voice") ||
                    lower.contains("switch voice") ||
                    lower.contains("set voice") ||
                    lower.startsWith("use voice ")
                )
        ) {
            val matchedVoice = VoiceProfile.CURATED_VOICES.firstOrNull { voice ->
                lower.contains(voice.displayName.lowercase(Locale.ROOT)) ||
                    lower.contains(voice.id.lowercase(Locale.ROOT).replace('_', ' '))
            }
            if (matchedVoice != null) {
                return VoiceCommandIntent.SwitchVoice(matchedVoice)
            }
        }

        // 3. Real device battery diagnostics command
        if (trimmed.length <= 56 && (
                lower == "battery" ||
                    lower == "battery status" ||
                    lower.contains("check battery") ||
                    lower.contains("battery level") ||
                    lower.contains("battery percentage")
                )
        ) {
            return VoiceCommandIntent.ReadBatteryStatus
        }

        // 4. Open installed app command (requires explicit user confirmation before launching)
        val openPrefixes = listOf("open ", "launch ", "start app ")
        val matchedPrefix = openPrefixes.firstOrNull { lower.startsWith(it) }
        if (matchedPrefix != null && trimmed.length <= 48) {
            val candidate = trimmed.substring(matchedPrefix.length).trim().trimEnd('.', '!', '?')
            if (candidate.isNotBlank() && !candidate.contains("camera permission") && !candidate.contains("question")) {
                return VoiceCommandIntent.RequestOpenApp(candidate)
            }
        }

        return VoiceCommandIntent.AiQuery(trimmed)
    }

    fun findLaunchableApp(context: Context, query: String): PendingAppLaunchConfirmation? {
        val cleanQuery = query.trim().lowercase(Locale.ROOT)
        if (cleanQuery.isBlank()) return null
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }
        val match = resolveInfos.firstOrNull { info ->
            val label = info.loadLabel(pm).toString().lowercase(Locale.ROOT)
            val pkg = info.activityInfo?.packageName.orEmpty().lowercase(Locale.ROOT)
            label == cleanQuery || label.contains(cleanQuery) || pkg.endsWith(".$cleanQuery")
        } ?: return null

        val pkgName = match.activityInfo?.packageName ?: return null
        val appLabel = match.loadLabel(pm).toString()
        return PendingAppLaunchConfirmation(appLabel = appLabel, packageName = pkgName)
    }

    fun launchConfirmedApp(context: Context, packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return true
    }

    fun readDeviceDiagnostics(context: Context): DeviceDiagnosticsSnapshot {
        val appContext = context.applicationContext
        val batteryManager = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val batteryStatusIntent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

        val pctFromManager = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val level = batteryStatusIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryStatusIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pctFromIntent = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val finalPct = when {
            pctFromManager in 0..100 -> pctFromManager
            pctFromIntent in 0..100 -> pctFromIntent
            else -> 0
        }

        val status = batteryStatusIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val powerSave = powerManager?.isPowerSaveMode ?: false

        val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)

        return DeviceDiagnosticsSnapshot(
            batteryPercent = finalPct,
            isCharging = isCharging,
            powerSaveMode = powerSave,
            availableMemoryMb = memInfo.availMem / (1024L * 1024L),
            totalMemoryMb = memInfo.totalMem / (1024L * 1024L),
            isLowRamDevice = activityManager?.isLowRamDevice ?: false,
        )
    }
}
